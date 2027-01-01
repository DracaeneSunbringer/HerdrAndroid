package dev.herdr.android.connection

import dev.herdr.android.protocol.TranscriptAgentKind
import dev.herdr.android.protocol.TranscriptLocateHints
import dev.herdr.android.protocol.TranscriptLocation
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * Builds strictly read-only, non-PTY SSH `exec` commands and stdin payloads for single-round-trip
 * transcript discovery on POSIX and Windows hosts.
 *
 * - Writes zero temporary files on the remote host.
 * - Passes `cwd`, `pid`, and [TranscriptLocateHints] exclusively via UTF-8 JSON on stdin so
 *   untrusted terminal titles or prompts can never cause shell injection.
 * - Emits a single clean JSON object on stdout (`{"ok":true,"location":...}`).
 */
internal object RemoteTranscriptDiscoveryExec {

    sealed interface ParseResult {
        data class Found(val location: TranscriptLocation) : ParseResult
        data object NotFound : ParseResult
        data class Invalid(val reason: String) : ParseResult
    }

    data class ExecInvocation(
        val command: String,
        val stdinBytes: ByteArray
    )

    fun buildInvocation(
        platform: HostPlatform,
        agentKind: TranscriptAgentKind,
        pid: Long?,
        cwd: String,
        hints: TranscriptLocateHints
    ): ExecInvocation {
        val effectiveWindows = when (platform) {
            HostPlatform.WINDOWS -> true
            HostPlatform.UNIX -> false
            HostPlatform.AUTO -> looksLikeWindowsCwd(cwd)
        }
        val requestJson = buildRequestJson(
            isWindows = effectiveWindows,
            agentKind = agentKind,
            pid = pid,
            cwd = cwd,
            hints = hints
        )
        return if (effectiveWindows) {
            val stdin = "$WINDOWS_SCRIPT_B64\n$requestJson\n".toByteArray(StandardCharsets.UTF_8)
            ExecInvocation(command = WINDOWS_COMMAND, stdinBytes = stdin)
        } else {
            val stdin = "$POSIX_SCRIPT_B64\n$requestJson\n".toByteArray(StandardCharsets.UTF_8)
            ExecInvocation(command = POSIX_COMMAND, stdinBytes = stdin)
        }
    }

    fun parseStdout(stdout: String, expectedAgent: TranscriptAgentKind): ParseResult {
        val trimmed = stdout.trim()
        if (trimmed.isEmpty()) return ParseResult.Invalid("empty stdout")
        val jsonLine = trimmed.lineSequence().lastOrNull { it.trim().startsWith("{") }?.trim()
            ?: return ParseResult.Invalid("no JSON object in stdout")
        val obj = try {
            JSONObject(jsonLine)
        } catch (err: Exception) {
            return ParseResult.Invalid("malformed JSON: ${err.message}")
        }
        if (!obj.optBoolean("ok", false)) {
            return ParseResult.Invalid("helper returned ok=false")
        }
        if (!obj.has("location") || obj.isNull("location")) {
            return ParseResult.NotFound
        }
        val loc = obj.optJSONObject("location") ?: return ParseResult.Invalid("location is not an object")
        val sessionId = loc.optString("sessionId", "").trim()
        val path = loc.optString("path", "").trim()
        val fileSize = loc.optLong("fileSize", 0L).coerceAtLeast(0L)
        if (sessionId.isEmpty() || path.isEmpty()) {
            return ParseResult.Invalid("missing sessionId or path")
        }
        return ParseResult.Found(
            TranscriptLocation(
                agentKind = expectedAgent,
                sessionId = sessionId,
                path = path,
                fileSize = fileSize
            )
        )
    }

    private fun looksLikeWindowsCwd(cwd: String): Boolean {
        val norm = cwd.trim()
        return (norm.length >= 2 && norm[0].isLetter() && norm[1] == ':') ||
            (norm.length >= 3 && (norm[0] == '/' || norm[0] == '\\') && norm[1].isLetter() && norm[2] == ':') ||
            norm.startsWith("\\\\")
    }

    private fun buildRequestJson(
        isWindows: Boolean,
        agentKind: TranscriptAgentKind,
        pid: Long?,
        cwd: String,
        hints: TranscriptLocateHints
    ): String {
        val hintsObj = JSONObject()
            .put("userPrompts", JSONArray(hints.userPrompts))
            .put("assistantAnchors", JSONArray(hints.assistantAnchors))
            .put("claimedPaths", JSONArray(hints.claimedPaths.toList()))
            .put("terminalTitle", hints.terminalTitle ?: JSONObject.NULL)
        return JSONObject()
            .put("agent", agentKind.wireName)
            .put("pid", pid ?: JSONObject.NULL)
            .put("cwd", cwd)
            .put("isWindows", isWindows)
            .put("hints", hintsObj)
            .toString()
    }

    private val POSIX_BOOTSTRAP =
        """import sys,base64,json;s=base64.b64decode(sys.stdin.readline().strip()).decode("utf-8");""" +
            """r=json.loads(sys.stdin.read());exec(compile(s,"<herdr-locate>","exec"),{"REQ":r})"""

    private val POSIX_COMMAND: String =
        "if command -v python3 >/dev/null 2>&1; then exec python3 -c '$POSIX_BOOTSTRAP'; " +
            "elif command -v python >/dev/null 2>&1; then exec python -c '$POSIX_BOOTSTRAP'; " +
            "else exit 127; fi"

    private val WINDOWS_BOOTSTRAP = """
        ${'$'}ErrorActionPreference='Stop'
        ${'$'}ProgressPreference='SilentlyContinue'
        [Console]::InputEncoding=[Text.UTF8Encoding]::new(${'$'}false)
        [Console]::OutputEncoding=[Text.UTF8Encoding]::new(${'$'}false)
        ${'$'}raw=[Console]::In.ReadToEnd()
        ${'$'}nl=${'$'}raw.IndexOf("`n")
        if (${'$'}nl -lt 1) { throw 'missing script' }
        ${'$'}src=[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String(${'$'}raw.Substring(0,${'$'}nl).Trim()))
        ${'$'}req=${'$'}raw.Substring(${'$'}nl+1)|ConvertFrom-Json
        & ([ScriptBlock]::Create(${'$'}src)) ${'$'}req
    """.trimIndent()

    private val WINDOWS_COMMAND: String =
        "powershell.exe -NoLogo -NoProfile -NonInteractive -ExecutionPolicy Bypass -EncodedCommand " +
            Base64.getEncoder().encodeToString(WINDOWS_BOOTSTRAP.toByteArray(Charsets.UTF_16LE))

    private val POSIX_PYTHON_SCRIPT = """
import os, re, json, datetime

TAG_STRIP_RE = re.compile(r'</?(?:USER_REQUEST|hc)(?:\s[^>]*)?>', re.IGNORECASE)
WS_RE = re.compile(r'\s+')
CODEX_TYPE_RE = re.compile(r'"type"\s*:\s*"session_meta"')
CODEX_CWD_RE = re.compile(r'"cwd"\s*:\s*"((?:\\.|[^"\\])*)"')
CODEX_ID_RE = re.compile(r'"(?:id|session_id)"\s*:\s*"((?:\\.|[^"\\])*)"')

def normalize_match_text(raw):
    if not raw:
        return ''
    s = raw.replace('\\r\\n', ' ').replace('\\n', ' ').replace('\\r', ' ').replace('\\t', ' ')
    s = s.replace('\\"', '"').replace('\\\\', '\\')
    s = TAG_STRIP_RE.sub(' ', s)
    s = s.replace('**', '').replace('`', '')
    s = WS_RE.sub(' ', s).strip().lower()
    return s

def normalize_compare_path(p, is_windows):
    if not p or not p.strip():
        return ''
    norm = p.strip().replace('\\', '/')
    if len(norm) >= 3 and norm[0] == '/' and norm[1].isalpha() and norm[2] == ':':
        norm = norm[1:]
    while len(norm) > 3 and norm.endswith('/'):
        norm = norm[:-1]
    win = (len(norm) >= 2 and norm[0].isalpha() and norm[1] == ':') or norm.startswith('//') or is_windows
    return norm.lower() if win else norm

def is_uuid36(s):
    if not isinstance(s, str) or len(s) != 36:
        return False
    for i, c in enumerate(s):
        if i in (8, 13, 18, 23):
            if c != '-':
                return False
        else:
            if not (('0' <= c <= '9') or ('a' <= c <= 'f') or ('A' <= c <= 'F')):
                return False
    return True

def build_cwd_boundary_variants(raw_cwd, norm_cwd):
    s = raw_cwd.strip().replace('\\', '/')
    if len(s) >= 3 and s[0] == '/' and s[1].isalpha() and s[2] == ':':
        s = s[1:]
    if len(s) > 3:
        s = s.rstrip('/')
    bs = s.replace('/', '\\')
    je = bs.replace('\\', '\\\\')
    out = []
    for v in (je, bs, s, norm_cwd):
        if v and v not in out:
            out.append(v)
    return out

def contains_cwd_boundary(text, needle):
    if not text or not needle:
        return False
    lt = text.lower()
    ln = needle.lower()
    pos = 0
    nlen = len(ln)
    tlen = len(lt)
    while pos < tlen:
        idx = lt.find(ln, pos)
        if idx < 0:
            return False
        after = idx + nlen
        if after >= tlen:
            return True
        if lt[after] in ('\\', '/', '"', "'", '\r', '\n', ' ', '`', '<'):
            return True
        pos = after
    return False

def read_tail_bytes(path, max_bytes):
    try:
        st = os.stat(path)
        if st.st_size <= 0:
            return b'', 0
        read_len = min(st.st_size, max_bytes)
        start_off = st.st_size - read_len
        with open(path, 'rb') as f:
            f.seek(start_off)
            return f.read(read_len), start_off
    except Exception:
        return b'', 0

def read_head_bytes(path, max_bytes):
    try:
        with open(path, 'rb') as f:
            return f.read(max_bytes)
    except Exception:
        return b''

def decode_utf8_lines(buf, skip_first_partial):
    if not buf:
        return []
    start = 0
    if skip_first_partial:
        nl = buf.find(b'\n')
        if nl < 0:
            return []
        start = nl + 1
    return buf[start:].decode('utf-8', errors='replace').splitlines()

def stat_file(path):
    try:
        st = os.stat(path)
        if os.path.isfile(path):
            return {'name': os.path.basename(path), 'path': path, 'size': st.st_size, 'mtime': int(st.st_mtime)}
    except Exception:
        pass
    return None

def score_candidate_from_tail(path, hints, matched_prompts, fallback_full_path=None):
    user_prompts = hints.get('userPrompts') or []
    assistant_anchors = hints.get('assistantAnchors') or []
    if not user_prompts and not assistant_anchors:
        return 0

    def read_norm_tail(p):
        b, _ = read_tail_bytes(p, 131072)
        return normalize_match_text(b.decode('utf-8', errors='replace')) if b else ''

    score = 0
    assist_bonus = 0
    norm_tail = read_norm_tail(path)
    if norm_tail:
        for p_idx, raw_p in enumerate(user_prompts):
            if p_idx not in matched_prompts:
                np = normalize_match_text(raw_p)
                if len(np) >= 6 and np in norm_tail:
                    score += 480 if p_idx == 0 else 240
                    matched_prompts.add(p_idx)
        for a_idx, raw_a in enumerate(assistant_anchors):
            na = normalize_match_text(raw_a)
            if len(na) >= 8 and na in norm_tail:
                assist_bonus += 350 if a_idx == 0 else 180

    if assist_bonus == 0 and fallback_full_path and 'truncated_fields' in norm_tail:
        fst = stat_file(fallback_full_path)
        if fst and fst['size'] > 0:
            norm_full = read_norm_tail(fst['path'])
            if norm_full:
                for p_idx, raw_p in enumerate(user_prompts):
                    if p_idx not in matched_prompts:
                        np = normalize_match_text(raw_p)
                        if len(np) >= 6 and np in norm_full:
                            score += 480 if p_idx == 0 else 240
                            matched_prompts.add(p_idx)
                for a_idx, raw_a in enumerate(assistant_anchors):
                    na = normalize_match_text(raw_a)
                    if len(na) >= 8 and na in norm_full:
                        assist_bonus += 350 if a_idx == 0 else 180

    return score + min(assist_bonus, 800)

def resolve_agy_log(agy_root, uuid):
    if not uuid:
        return None
    logs_dir = os.path.join(agy_root, 'brain', uuid, '.system_generated', 'logs')
    for fn in ('transcript.jsonl', 'transcript_full.jsonl'):
        st = stat_file(os.path.join(logs_dir, fn))
        if st:
            return st
    return None

def filter_agy_uuids_by_cwd(agy_root, uuids, raw_cwd, norm_cwd, max_matches=8):
    cands = []
    for u in uuids:
        st = resolve_agy_log(agy_root, u)
        if st and st['size'] > 0:
            cands.append((u, st))
    cands.sort(key=lambda x: x[1]['mtime'], reverse=True)
    variants = build_cwd_boundary_variants(raw_cwd, norm_cwd)
    out = []
    for u, st in cands[:24]:
        matched = False
        try:
            b, _ = read_tail_bytes(st['path'], 131072)
            tail_txt = b.decode('utf-8', errors='replace')
            if any(contains_cwd_boundary(tail_txt, v) for v in variants):
                matched = True
            elif st['size'] > 131072:
                hb = read_head_bytes(st['path'], 65536)
                head_txt = hb.decode('utf-8', errors='replace')
                if any(contains_cwd_boundary(head_txt, v) for v in variants):
                    matched = True
        except Exception:
            matched = False
        if matched:
            out.append((u, st))
            if len(out) >= max_matches:
                break
    return out

def locate_agy(home, raw_cwd, norm_cwd, hints, is_windows, claimed_set):
    agy_root = os.path.join(home, '.gemini', 'antigravity-cli')
    conv_dir = os.path.join(agy_root, 'conversations')
    wal_mtime = {}
    db_mtime = {}
    try:
        with os.scandir(conv_dir) as it:
            for e in it:
                if not e.is_file():
                    continue
                name = e.name
                mt = int(e.stat().st_mtime)
                if name.endswith('.db-wal') or name.endswith('.db-shm'):
                    u = name.split('.db-')[0]
                    if is_uuid36(u) and mt >= wal_mtime.get(u, 0):
                        wal_mtime[u] = mt
                elif name.endswith('.db'):
                    u = name[:-3]
                    if is_uuid36(u):
                        db_mtime[u] = mt
    except Exception:
        pass
    active_wal_set = set(wal_mtime.keys())
    active_wal_uuids = [u for u, _ in sorted(wal_mtime.items(), key=lambda kv: kv[1], reverse=True)]
    recent_db_uuids = [u for u, _ in sorted(db_mtime.items(), key=lambda kv: kv[1], reverse=True)]

    if not norm_cwd:
        if len(active_wal_uuids) == 1:
            u = active_wal_uuids[0]
            st = resolve_agy_log(agy_root, u)
            if st:
                return {'sessionId': u, 'path': st['path'], 'fileSize': st['size']}
        return None

    ordered = {}
    history_prompts = {}
    other_ws = set()
    hist_path = os.path.join(agy_root, 'history.jsonl')
    hst = stat_file(hist_path)
    if hst and hst['size'] > 0:
        buf, start_off = read_tail_bytes(hist_path, 524288)
        lines = decode_utf8_lines(buf, start_off > 0)
        for ln in reversed(lines):
            ln = ln.strip()
            if not ln:
                continue
            try:
                obj = json.loads(ln)
            except Exception:
                continue
            ws = normalize_compare_path(str(obj.get('workspace') or ''), is_windows)
            cid = str(obj.get('conversationId') or '')
            if not is_uuid36(cid):
                continue
            if ws != norm_cwd:
                if ws and cid not in ordered:
                    other_ws.add(cid)
                continue
            other_ws.discard(cid)
            disp = str(obj.get('display') or '').strip()
            if disp:
                pl = history_prompts.setdefault(cid, [])
                if len(pl) < 6:
                    pl.append(disp)
            if cid not in ordered and len(ordered) < 16:
                st = resolve_agy_log(agy_root, cid)
                if st and (st['size'] > 0 or cid in active_wal_set):
                    ordered[cid] = st

    extra_wal = [u for u in active_wal_uuids if u not in ordered and u not in other_ws]
    if extra_wal:
        for cid, st in filter_agy_uuids_by_cwd(agy_root, extra_wal, raw_cwd, norm_cwd):
            ordered.setdefault(cid, st)

    if not ordered:
        rem_db = [u for u in recent_db_uuids if u not in active_wal_set and u not in other_ws]
        if rem_db:
            for cid, st in filter_agy_uuids_by_cwd(agy_root, rem_db, raw_cwd, norm_cwd):
                ordered.setdefault(cid, st)

    if not ordered:
        brain_uuids = []
        try:
            with os.scandir(os.path.join(agy_root, 'brain')) as it:
                for e in it:
                    if e.is_dir() and is_uuid36(e.name) and e.name not in active_wal_set and e.name not in db_mtime:
                        brain_uuids.append(e.name)
        except Exception:
            pass
        if brain_uuids:
            for cid, st in filter_agy_uuids_by_cwd(agy_root, brain_uuids, raw_cwd, norm_cwd):
                ordered.setdefault(cid, st)

    if not ordered:
        return None
    if len(ordered) == 1:
        cid, st = next(iter(ordered.items()))
        return {'sessionId': cid, 'path': st['path'], 'fileSize': st['size']}

    top = sorted(ordered.items(), key=lambda kv: kv[1]['mtime'], reverse=True)[:10]
    user_prompts = hints.get('userPrompts') or []
    has_anchors = bool(user_prompts or (hints.get('assistantAnchors') or []))
    best = top[0]
    best_score = -10**9
    for rank_idx, (cid, st) in enumerate(top):
        score = max(0, 30 - rank_idx * 3)
        if cid in active_wal_set:
            score += 150
        if st['path'] in claimed_set or normalize_compare_path(st['path'], is_windows) in claimed_set:
            score -= 180
        matched = set()
        hist_p = [normalize_match_text(x) for x in history_prompts.get(cid, [])]
        if hist_p and user_prompts:
            for p_idx, raw_p in enumerate(user_prompts):
                np = normalize_match_text(raw_p)
                if len(np) >= 6:
                    if any((np in hp) or (len(hp) >= 6 and hp in np) for hp in hist_p):
                        score += 520 if p_idx == 0 else 260
                        matched.add(p_idx)
                elif 2 <= len(np) <= 5:
                    if hist_p[0] == np:
                        score += 90 if p_idx == 0 else 30
                        matched.add(p_idx)
        if has_anchors:
            fb = None
            if os.path.basename(st['path']).lower() == 'transcript.jsonl':
                fb = os.path.join(os.path.dirname(st['path']), 'transcript_full.jsonl')
            score += score_candidate_from_tail(st['path'], hints, matched, fb)
        if score > best_score or (score == best_score and st['mtime'] > best[1]['mtime']):
            best_score = score
            best = (cid, st)
    return {'sessionId': best[0], 'path': best[1]['path'], 'fileSize': best[1]['size']}

def unescape_json_str(body):
    try:
        return json.loads('"' + body + '"')
    except Exception:
        return body

def read_codex_session_meta(path, fallback_name):
    try:
        st_size = os.path.getsize(path)
        if st_size <= 0:
            return None
        with open(path, 'rb') as f:
            fast = f.read(min(st_size, 4096))
            nl = fast.find(b'\n')
            def parse_line(buf, nl_idx):
                sl = buf[:nl_idx] if nl_idx >= 0 else buf
                line = sl.decode('utf-8', errors='replace').lstrip('\ufeff').strip()
                if not line:
                    return None
                try:
                    obj = json.loads(line)
                except Exception:
                    return None
                if obj.get('type') != 'session_meta':
                    return None
                pl = obj.get('payload')
                if not isinstance(pl, dict):
                    return None
                cwd = str(pl.get('cwd') or '')
                if not cwd.strip():
                    return None
                sid = str(pl.get('id') or '').strip() or str(pl.get('session_id') or '').strip() or os.path.splitext(fallback_name)[0]
                return sid, cwd
            if nl >= 0 or st_size <= 4096:
                return parse_line(fast, nl)
            prefix = fast.decode('utf-8', errors='replace').lstrip('\ufeff')
            if CODEX_TYPE_RE.search(prefix[:512]):
                m_cwd = CODEX_CWD_RE.search(prefix)
                if m_cwd:
                    cwd = unescape_json_str(m_cwd.group(1))
                    if cwd.strip():
                        m_id = CODEX_ID_RE.search(prefix)
                        sid = unescape_json_str(m_id.group(1)).strip() if m_id else ''
                        if not sid:
                            sid = os.path.splitext(fallback_name)[0]
                        return sid, cwd
            rem_len = min(st_size, 262144) - len(fast)
            full = fast + (f.read(rem_len) if rem_len > 0 else b'')
            return parse_line(full, full.find(b'\n'))
    except Exception:
        return None

def locate_codex(home, norm_cwd, hints, is_windows, claimed_set):
    if not norm_cwd:
        return None
    codex_dir = os.path.join(home, '.codex')
    sessions_dir = os.path.join(codex_dir, 'sessions')
    raw_title = str(hints.get('terminalTitle') or '')
    if ' | ' in raw_title:
        raw_title = raw_title.rsplit(' | ', 1)[0]
    norm_title = normalize_match_text(raw_title)
    thread_by_id = {}
    title_matched = []
    seen_ids = set()

    idx_path = os.path.join(codex_dir, 'session_index.jsonl')
    ist = stat_file(idx_path)
    if ist and ist['size'] > 0:
        buf, start_off = read_tail_bytes(idx_path, 262144)
        for ln in reversed(decode_utf8_lines(buf, start_off > 0)):
            ln = ln.strip()
            if not ln:
                continue
            try:
                obj = json.loads(ln)
            except Exception:
                continue
            tid = str(obj.get('id') or '').strip()
            if not tid:
                continue
            tname = str(obj.get('thread_name') or '').strip()
            if tname:
                thread_by_id.setdefault(tid, tname)
                if len(norm_title) >= 2 and len(title_matched) < 8:
                    nt = normalize_match_text(tname)
                    ok = bool(nt) and (nt == norm_title or (len(norm_title) >= 6 and (norm_title in nt or nt in norm_title)))
                    if ok and tid not in seen_ids:
                        seen_ids.add(tid)
                        title_matched.append((tid, str(obj.get('updated_at') or '').strip()))

    cands_by_path = {}
    for tid, upd in title_matched:
        if len(upd) >= 10:
            try:
                dt = datetime.date.fromisoformat(upd[:10])
                suffix = '-' + tid + '.jsonl'
                exact = tid + '.jsonl'
                for delta in (1, 0, -1):
                    d = dt + datetime.timedelta(days=delta)
                    ddir = os.path.join(sessions_dir, '%04d' % d.year, '%02d' % d.month, '%02d' % d.day)
                    try:
                        with os.scandir(ddir) as it:
                            hit = None
                            for e in it:
                                if e.is_file() and (e.name.endswith(suffix) or e.name == exact):
                                    st = e.stat()
                                    hit = {'name': e.name, 'path': e.path, 'size': st.st_size, 'mtime': int(st.st_mtime)}
                                    break
                            if hit:
                                cands_by_path.setdefault(hit['path'], hit)
                                break
                    except Exception:
                        pass
            except Exception:
                pass

    collected = []
    max_scan = 240
    top_dirs = []
    top_files = []
    try:
        with os.scandir(sessions_dir) as it:
            for e in it:
                if e.is_file() and e.name.endswith('.jsonl'):
                    st = e.stat()
                    top_files.append({'name': e.name, 'path': e.path, 'size': st.st_size, 'mtime': int(st.st_mtime)})
                elif e.is_dir():
                    top_dirs.append((e.name, e.path))
    except Exception:
        pass
    top_files.sort(key=lambda x: x['mtime'], reverse=True)
    for f in top_files:
        collected.append(f)
        if len(collected) >= max_scan:
            break
    if len(collected) < max_scan:
        top_dirs.sort(key=lambda x: x[0], reverse=True)
        done = False
        for _, ypath in top_dirs:
            if done:
                break
            try:
                months = sorted([(e.name, e.path) for e in os.scandir(ypath) if e.is_dir()], key=lambda x: x[0], reverse=True)
            except Exception:
                months = []
            for _, mpath in months:
                if done:
                    break
                try:
                    days = sorted([(e.name, e.path) for e in os.scandir(mpath) if e.is_dir()], key=lambda x: x[0], reverse=True)
                except Exception:
                    days = []
                for _, dpath in days:
                    if done:
                        break
                    try:
                        with os.scandir(dpath) as it:
                            for e in it:
                                if e.is_file() and e.name.startswith('rollout-') and e.name.endswith('.jsonl'):
                                    st = e.stat()
                                    collected.append({'name': e.name, 'path': e.path, 'size': st.st_size, 'mtime': int(st.st_mtime)})
                                    if len(collected) >= max_scan:
                                        done = True
                                        break
                    except Exception:
                        pass
    collected.sort(key=lambda x: x['mtime'], reverse=True)
    for f in collected[:40]:
        cands_by_path.setdefault(f['path'], f)

    if not cands_by_path:
        return None

    matches = []
    for f in list(cands_by_path.values())[:32]:
        meta = read_codex_session_meta(f['path'], f['name'])
        if not meta:
            continue
        sid, mcwd = meta
        if normalize_compare_path(mcwd, is_windows) == norm_cwd:
            matches.append((sid, f))

    if not matches:
        return None
    if len(matches) == 1:
        sid, f = matches[0]
        return {'sessionId': sid, 'path': f['path'], 'fileSize': f['size']}

    top_m = matches[:12]
    has_anchors = bool((hints.get('userPrompts') or []) or (hints.get('assistantAnchors') or []))
    best = top_m[0]
    best_score = -10**9
    for idx, (sid, f) in enumerate(top_m):
        score = max(0, 30 - idx * 3)
        if f['path'] in claimed_set or normalize_compare_path(f['path'], is_windows) in claimed_set:
            score -= 180
        nt = normalize_match_text(thread_by_id.get(sid, ''))
        if len(norm_title) >= 2 and nt:
            if nt == norm_title:
                score += 650
            elif len(norm_title) >= 6 and (norm_title in nt or nt in norm_title):
                score += 380
        if has_anchors:
            score += score_candidate_from_tail(f['path'], hints, set())
        if score > best_score or (score == best_score and f['mtime'] > best[1]['mtime']):
            best_score = score
            best = (sid, f)
    return {'sessionId': best[0], 'path': best[1]['path'], 'fileSize': best[1]['size']}

def encode_claude_slug(cwd):
    n = cwd.strip()
    if len(n) >= 3 and n[0] in ('/', '\\') and n[1].isalpha() and n[2] == ':':
        n = n[1:]
    return ''.join(ch if ch.isalnum() else '-' for ch in n)

def locate_claude(home, pid, raw_cwd, norm_cwd, hints, is_windows, claimed_set):
    claude_root = os.path.join(home, '.claude')
    projects_dir = os.path.join(claude_root, 'projects')
    if pid is not None and pid > 0:
        pfile = os.path.join(claude_root, 'sessions', '%d.json' % pid)
        pst = stat_file(pfile)
        if pst and 1 <= pst['size'] <= 65536:
            try:
                with open(pfile, 'rb') as f:
                    sid = str(json.loads(f.read().decode('utf-8', errors='replace')).get('sessionId') or '')
            except Exception:
                sid = ''
            if sid:
                try:
                    with os.scandir(projects_dir) as it:
                        for e in it:
                            if not e.is_dir():
                                continue
                            hit = stat_file(os.path.join(e.path, sid + '.jsonl'))
                            if hit:
                                return {'sessionId': sid, 'path': hit['path'], 'fileSize': hit['size']}
                except Exception:
                    pass

    if not norm_cwd:
        return None
    pdir = os.path.join(projects_dir, encode_claude_slug(raw_cwd))
    jsonls = []
    try:
        with os.scandir(pdir) as it:
            for e in it:
                if e.is_file() and e.name.endswith('.jsonl'):
                    st = e.stat()
                    jsonls.append({'name': e.name, 'path': e.path, 'size': st.st_size, 'mtime': int(st.st_mtime)})
    except Exception:
        pass
    if not jsonls:
        return None
    jsonls.sort(key=lambda x: x['mtime'], reverse=True)
    by_sid = {os.path.splitext(f['name'])[0]: f for f in jsonls}
    ordered = {}
    history_prompts = {}
    hist_path = os.path.join(claude_root, 'history.jsonl')
    hst = stat_file(hist_path)
    if hst and hst['size'] > 0:
        buf, start_off = read_tail_bytes(hist_path, 131072)
        for ln in reversed(decode_utf8_lines(buf, start_off > 0)):
            ln = ln.strip()
            if not ln:
                continue
            try:
                obj = json.loads(ln)
            except Exception:
                continue
            proj = normalize_compare_path(str(obj.get('project') or ''), is_windows)
            sid = str(obj.get('sessionId') or '')
            if proj == norm_cwd and sid and sid in by_sid:
                disp = str(obj.get('display') or '').strip()
                if disp:
                    pl = history_prompts.setdefault(sid, [])
                    if len(pl) < 6:
                        pl.append(disp)
                if sid not in ordered and len(ordered) < 10:
                    ordered[sid] = by_sid[sid]

    for f in jsonls:
        sid = os.path.splitext(f['name'])[0]
        if sid not in ordered and len(ordered) < 10:
            ordered[sid] = f

    user_prompts = hints.get('userPrompts') or []
    has_anchors = bool(user_prompts or (hints.get('assistantAnchors') or []))
    if len(ordered) == 1 or (not has_anchors and not claimed_set):
        sid, f = next(iter(ordered.items()))
        return {'sessionId': sid, 'path': f['path'], 'fileSize': f['size']}

    top = sorted(ordered.items(), key=lambda kv: kv[1]['mtime'], reverse=True)[:10]
    best = top[0]
    best_score = -10**9
    for idx, (sid, f) in enumerate(top):
        score = max(0, 30 - idx * 3)
        if f['path'] in claimed_set or normalize_compare_path(f['path'], is_windows) in claimed_set:
            score -= 180
        matched = set()
        hist_p = [normalize_match_text(x) for x in history_prompts.get(sid, [])]
        if hist_p and user_prompts:
            for p_idx, raw_p in enumerate(user_prompts):
                np = normalize_match_text(raw_p)
                if len(np) >= 6 and any((np in hp) or (len(hp) >= 6 and hp in np) for hp in hist_p):
                    score += 520 if p_idx == 0 else 260
                    matched.add(p_idx)
        if has_anchors:
            score += score_candidate_from_tail(f['path'], hints, matched)
        if score > best_score or (score == best_score and f['mtime'] > best[1]['mtime']):
            best_score = score
            best = (sid, f)
    return {'sessionId': best[0], 'path': best[1]['path'], 'fileSize': best[1]['size']}

def main():
    home = os.path.expanduser('~')
    agent = REQ.get('agent')
    pid = REQ.get('pid')
    raw_cwd = str(REQ.get('cwd') or '')
    is_win = bool(REQ.get('isWindows'))
    hints = REQ.get('hints') or {}
    norm_cwd = normalize_compare_path(raw_cwd, is_win)
    claimed_set = set()
    for p in (hints.get('claimedPaths') or []):
        claimed_set.add(p)
        claimed_set.add(normalize_compare_path(p, is_win))
    if agent == 'agy':
        loc = locate_agy(home, raw_cwd, norm_cwd, hints, is_win, claimed_set)
    elif agent == 'codex':
        loc = locate_codex(home, norm_cwd, hints, is_win, claimed_set)
    elif agent == 'claude':
        loc = locate_claude(home, pid, raw_cwd, norm_cwd, hints, is_win, claimed_set)
    else:
        loc = None
    print(json.dumps({'ok': True, 'location': loc}, ensure_ascii=False))

main()
""".trimIndent()

    private val POSIX_SCRIPT_B64: String =
        Base64.getEncoder().encodeToString(POSIX_PYTHON_SCRIPT.toByteArray(StandardCharsets.UTF_8))

    private val WINDOWS_POWERSHELL_SCRIPT = """
param(${'$'}req)
${'$'}ErrorActionPreference='Stop'
${'$'}utf8=[Text.UTF8Encoding]::new(${'$'}false)
${'$'}tagRx=[regex]'</?(?:USER_REQUEST|hc)(?:\s[^>]*)?>'
${'$'}wsRx=[regex]'\s+'
${'$'}uuidRx=[regex]'^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}${'$'}'
${'$'}codexTypeRx=[regex]'"type"\s*:\s*"session_meta"'
${'$'}codexCwdRx=[regex]'"cwd"\s*:\s*"((?:\\.|[^"\\])*)"'
${'$'}codexIdRx=[regex]'"(?:id|session_id)"\s*:\s*"((?:\\.|[^"\\])*)"'

function NormText([string]${'$'}r) {
    if (-not ${'$'}r) { return '' }
    ${'$'}s=${'$'}r.Replace('\r\n',' ').Replace('\n',' ').Replace('\r',' ').Replace('\t',' ').Replace('\"','"').Replace('\\','\')
    ${'$'}s=${'$'}tagRx.Replace(${'$'}s,' ').Replace('**','').Replace('``','')
    return ${'$'}wsRx.Replace(${'$'}s,' ').Trim().ToLowerInvariant()
}
function NormPath([string]${'$'}p) {
    if (-not ${'$'}p -or -not ${'$'}p.Trim()) { return '' }
    ${'$'}n=${'$'}p.Trim().Replace('\','/')
    if (${'$'}n.Length -ge 3 -and ${'$'}n[0] -eq '/' -and [char]::IsLetter(${'$'}n[1]) -and ${'$'}n[2] -eq ':') { ${'$'}n=${'$'}n.Substring(1) }
    while (${'$'}n.Length -gt 3 -and ${'$'}n.EndsWith('/')) { ${'$'}n=${'$'}n.Substring(0,${'$'}n.Length-1) }
    return ${'$'}n.ToLowerInvariant()
}
function ToSftpPath([string]${'$'}p) {
    ${'$'}n=${'$'}p.Replace('\','/')
    if (${'$'}n.Length -ge 2 -and [char]::IsLetter(${'$'}n[0]) -and ${'$'}n[1] -eq ':') { return '/' + ${'$'}n }
    return ${'$'}n
}
function MtimeSec([IO.FileSystemInfo]${'$'}fi) { return [int64]([DateTimeOffset]${'$'}fi.LastWriteTimeUtc).ToUnixTimeSeconds() }
function ReadTail([string]${'$'}p,[int]${'$'}maxB) {
    try {
        ${'$'}fs=[IO.File]::Open(${'$'}p,[IO.FileMode]::Open,[IO.FileAccess]::Read,[IO.FileShare]::ReadWrite)
        try {
            ${'$'}len=${'$'}fs.Length; if (${'$'}len -le 0) { return @([byte[]]@(),0L) }
            ${'$'}n=[int][Math]::Min(${'$'}len,[int64]${'$'}maxB); ${'$'}off=${'$'}len-${'$'}n
            ${'$'}buf=New-Object byte[] ${'$'}n; [void]${'$'}fs.Seek(${'$'}off,[IO.SeekOrigin]::Begin)
            ${'$'}got=0; while (${'$'}got -lt ${'$'}n) { ${'$'}r=${'$'}fs.Read(${'$'}buf,${'$'}got,${'$'}n-${'$'}got); if (${'$'}r -le 0) { break }; ${'$'}got+=${'$'}r }
            if (${'$'}got -lt ${'$'}n) { ${'$'}tmp=New-Object byte[] ${'$'}got; [Array]::Copy(${'$'}buf,${'$'}tmp,${'$'}got); ${'$'}buf=${'$'}tmp }
            return @(${'$'}buf,${'$'}off)
        } finally { ${'$'}fs.Dispose() }
    } catch { return @([byte[]]@(),0L) }
}
function ReadHead([string]${'$'}p,[int]${'$'}maxB) {
    try {
        ${'$'}fs=[IO.File]::Open(${'$'}p,[IO.FileMode]::Open,[IO.FileAccess]::Read,[IO.FileShare]::ReadWrite)
        try {
            ${'$'}n=[int][Math]::Min(${'$'}fs.Length,[int64]${'$'}maxB); if (${'$'}n -le 0) { return [byte[]]@() }
            ${'$'}buf=New-Object byte[] ${'$'}n; ${'$'}got=0
            while (${'$'}got -lt ${'$'}n) { ${'$'}r=${'$'}fs.Read(${'$'}buf,${'$'}got,${'$'}n-${'$'}got); if (${'$'}r -le 0) { break }; ${'$'}got+=${'$'}r }
            if (${'$'}got -lt ${'$'}n) { ${'$'}tmp=New-Object byte[] ${'$'}got; [Array]::Copy(${'$'}buf,${'$'}tmp,${'$'}got); ${'$'}buf=${'$'}tmp }
            return ${'$'}buf
        } finally { ${'$'}fs.Dispose() }
    } catch { return [byte[]]@() }
}
function DecodeLines([byte[]]${'$'}buf,[bool]${'$'}skipFirst) {
    if (-not ${'$'}buf -or ${'$'}buf.Length -eq 0) { return @() }
    ${'$'}s=0
    if (${'$'}skipFirst) { ${'$'}nl=[Array]::IndexOf(${'$'}buf,[byte]10); if (${'$'}nl -lt 0) { return @() }; ${'$'}s=${'$'}nl+1 }
    ${'$'}txt=${'$'}utf8.GetString(${'$'}buf,${'$'}s,${'$'}buf.Length-${'$'}s)
    return ${'$'}txt.Replace("`r`n","`n").Replace("`r","`n").Split("`n")
}
function ContainsCwd([string]${'$'}txt,[string]${'$'}needle) {
    if (-not ${'$'}txt -or -not ${'$'}needle) { return ${'$'}false }
    ${'$'}pos=0
    while (${'$'}pos -lt ${'$'}txt.Length) {
        ${'$'}idx=${'$'}txt.IndexOf(${'$'}needle,${'$'}pos,[StringComparison]::OrdinalIgnoreCase)
        if (${'$'}idx -lt 0) { return ${'$'}false }
        ${'$'}after=${'$'}idx+${'$'}needle.Length
        if (${'$'}after -ge ${'$'}txt.Length) { return ${'$'}true }
        ${'$'}ch=${'$'}txt[${'$'}after]
        if (${'$'}ch -in @('\','/','"',"'","`r","`n",' ','``','<')) { return ${'$'}true }
        ${'$'}pos=${'$'}after
    }
    return ${'$'}false
}
function ScoreTail([string]${'$'}p,${'$'}hints,[Collections.Generic.HashSet[int]]${'$'}matched,[string]${'$'}fbFull) {
    ${'$'}ups=@(${'$'}hints.userPrompts); ${'$'}aas=@(${'$'}hints.assistantAnchors)
    if (${'$'}ups.Count -eq 0 -and ${'$'}aas.Count -eq 0) { return 0 }
    ${'$'}score=0; ${'$'}ab=0
    ${'$'}rt=ReadTail ${'$'}p 131072
    ${'$'}nt=if (${'$'}rt[0].Length -gt 0) { NormText (${'$'}utf8.GetString(${'$'}rt[0])) } else { '' }
    if (${'$'}nt) {
        for (${'$'}i=0;${'$'}i -lt ${'$'}ups.Count;${'$'}i++) {
            if (-not ${'$'}matched.Contains(${'$'}i)) {
                ${'$'}np=NormText ([string]${'$'}ups[${'$'}i])
                if (${'$'}np.Length -ge 6 -and ${'$'}nt.Contains(${'$'}np)) { ${'$'}score+=if(${'$'}i -eq 0){480}else{240}; [void]${'$'}matched.Add(${'$'}i) }
            }
        }
        for (${'$'}i=0;${'$'}i -lt ${'$'}aas.Count;${'$'}i++) {
            ${'$'}na=NormText ([string]${'$'}aas[${'$'}i])
            if (${'$'}na.Length -ge 8 -and ${'$'}nt.Contains(${'$'}na)) { ${'$'}ab+=if(${'$'}i -eq 0){350}else{180} }
        }
    }
    if (${'$'}ab -eq 0 -and ${'$'}fbFull -and ${'$'}nt.Contains('truncated_fields') -and (Test-Path -LiteralPath ${'$'}fbFull -PathType Leaf)) {
        ${'$'}rf=ReadTail ${'$'}fbFull 131072
        ${'$'}nf=if (${'$'}rf[0].Length -gt 0) { NormText (${'$'}utf8.GetString(${'$'}rf[0])) } else { '' }
        if (${'$'}nf) {
            for (${'$'}i=0;${'$'}i -lt ${'$'}ups.Count;${'$'}i++) {
                if (-not ${'$'}matched.Contains(${'$'}i)) {
                    ${'$'}np=NormText ([string]${'$'}ups[${'$'}i])
                    if (${'$'}np.Length -ge 6 -and ${'$'}nf.Contains(${'$'}np)) { ${'$'}score+=if(${'$'}i -eq 0){480}else{240}; [void]${'$'}matched.Add(${'$'}i) }
                }
            }
            for (${'$'}i=0;${'$'}i -lt ${'$'}aas.Count;${'$'}i++) {
                ${'$'}na=NormText ([string]${'$'}aas[${'$'}i])
                if (${'$'}na.Length -ge 8 -and ${'$'}nf.Contains(${'$'}na)) { ${'$'}ab+=if(${'$'}i -eq 0){350}else{180} }
            }
        }
    }
    return ${'$'}score + [Math]::Min(${'$'}ab,800)
}

${'$'}homeDir=[Environment]::GetFolderPath('UserProfile')
${'$'}rawCwd=[string]${'$'}req.cwd; ${'$'}normCwd=NormPath ${'$'}rawCwd
${'$'}hints=${'$'}req.hints
${'$'}claimed=[Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
foreach (${'$'}cp in @(${'$'}hints.claimedPaths)) { if (${'$'}cp) { [void]${'$'}claimed.Add([string]${'$'}cp); [void]${'$'}claimed.Add((NormPath ([string]${'$'}cp))) } }
${'$'}loc=${'$'}null

if (${'$'}req.agent -eq 'agy') {
    ${'$'}agyRoot=Join-Path ${'$'}homeDir '.gemini\antigravity-cli'
    ${'$'}walM=@{}; ${'$'}dbM=@{}
    ${'$'}convDir=Join-Path ${'$'}agyRoot 'conversations'
    if (Test-Path -LiteralPath ${'$'}convDir -PathType Container) {
        foreach (${'$'}f in [IO.DirectoryInfo]::new(${'$'}convDir).EnumerateFiles()) {
            ${'$'}mt=MtimeSec ${'$'}f
            if (${'$'}f.Name.EndsWith('.db-wal') -or ${'$'}f.Name.EndsWith('.db-shm')) {
                ${'$'}u=${'$'}f.Name.Substring(0,${'$'}f.Name.IndexOf('.db-'))
                if (${'$'}uuidRx.IsMatch(${'$'}u) -and (-not ${'$'}walM.ContainsKey(${'$'}u) -or ${'$'}mt -ge ${'$'}walM[${'$'}u])) { ${'$'}walM[${'$'}u]=${'$'}mt }
            } elseif (${'$'}f.Name.EndsWith('.db')) {
                ${'$'}u=${'$'}f.Name.Substring(0,${'$'}f.Name.Length-3)
                if (${'$'}uuidRx.IsMatch(${'$'}u)) { ${'$'}dbM[${'$'}u]=${'$'}mt }
            }
        }
    }
    function ResAgy([string]${'$'}u) {
        ${'$'}ld=Join-Path ${'$'}agyRoot "brain\${'$'}u\.system_generated\logs"
        foreach (${'$'}fn in @('transcript.jsonl','transcript_full.jsonl')) {
            ${'$'}fp=Join-Path ${'$'}ld ${'$'}fn
            if (Test-Path -LiteralPath ${'$'}fp -PathType Leaf) { ${'$'}fi=[IO.FileInfo]::new(${'$'}fp); return @{path=${'$'}fp;sftp=(ToSftpPath ${'$'}fp);size=${'$'}fi.Length;mtime=(MtimeSec ${'$'}fi);name=${'$'}fi.Name} }
        }
        return ${'$'}null
    }
    function FiltAgy(${'$'}uuids) {
        ${'$'}cands=[Collections.Generic.List[object]]::new()
        foreach (${'$'}u in ${'$'}uuids) { ${'$'}st=ResAgy ${'$'}u; if (${'$'}st -and ${'$'}st.size -gt 0) { ${'$'}cands.Add(@(${'$'}u,${'$'}st)) } }
        ${'$'}sorted=${'$'}cands|Sort-Object { -${'$'}_[1].mtime }
        ${'$'}sl=${'$'}rawCwd.Trim().Replace('\','/'); if (${'$'}sl.Length -ge 3 -and ${'$'}sl[0] -eq '/' -and [char]::IsLetter(${'$'}sl[1]) -and ${'$'}sl[2] -eq ':') { ${'$'}sl=${'$'}sl.Substring(1) }
        if (${'$'}sl.Length -gt 3) { ${'$'}sl=${'$'}sl.TrimEnd('/') }
        ${'$'}bs=${'$'}sl.Replace('/','\'); ${'$'}je=${'$'}bs.Replace('\','\\')
        ${'$'}vars=@(${'$'}je,${'$'}bs,${'$'}sl,${'$'}normCwd)|Where-Object { ${'$'}_ }|Select-Object -Unique
        ${'$'}out=[Collections.Generic.List[object]]::new(); ${'$'}n=0
        foreach (${'$'}pair in ${'$'}sorted) {
            if (${'$'}n -ge 24) { break }; ${'$'}n++
            ${'$'}st=${'$'}pair[1]; ${'$'}ok=${'$'}false
            ${'$'}rt=ReadTail ${'$'}st.path 131072; ${'$'}tt=${'$'}utf8.GetString(${'$'}rt[0])
            foreach (${'$'}v in ${'$'}vars) { if (ContainsCwd ${'$'}tt ${'$'}v) { ${'$'}ok=${'$'}true; break } }
            if (-not ${'$'}ok -and ${'$'}st.size -gt 131072) {
                ${'$'}ht=${'$'}utf8.GetString((ReadHead ${'$'}st.path 65536))
                foreach (${'$'}v in ${'$'}vars) { if (ContainsCwd ${'$'}ht ${'$'}v) { ${'$'}ok=${'$'}true; break } }
            }
            if (${'$'}ok) { ${'$'}out.Add(${'$'}pair); if (${'$'}out.Count -ge 8) { break } }
        }
        return ${'$'}out
    }
    ${'$'}walIds=@(${'$'}walM.GetEnumerator()|Sort-Object -Property Value -Descending|ForEach-Object { ${'$'}_.Key })
    ${'$'}dbIds=@(${'$'}dbM.GetEnumerator()|Sort-Object -Property Value -Descending|ForEach-Object { ${'$'}_.Key })
    if (-not ${'$'}normCwd) {
        if (${'$'}walIds.Count -eq 1) { ${'$'}st=ResAgy ${'$'}walIds[0]; if (${'$'}st) { ${'$'}loc=@{sessionId=${'$'}walIds[0];path=${'$'}st.sftp;fileSize=${'$'}st.size} } }
    } else {
        ${'$'}ord=[ordered]@{}; ${'$'}hp=@{}; ${'$'}other=[Collections.Generic.HashSet[string]]::new()
        ${'$'}histP=Join-Path ${'$'}agyRoot 'history.jsonl'
        if (Test-Path -LiteralPath ${'$'}histP -PathType Leaf) {
            ${'$'}rt=ReadTail ${'$'}histP 524288; ${'$'}lines=DecodeLines ${'$'}rt[0] (${'$'}rt[1] -gt 0)
            for (${'$'}i=${'$'}lines.Length-1;${'$'}i -ge 0;${'$'}i--) {
                ${'$'}ln=${'$'}lines[${'$'}i].Trim(); if (-not ${'$'}ln) { continue }
                try { ${'$'}o=${'$'}ln|ConvertFrom-Json } catch { continue }
                ${'$'}cid=[string]${'$'}o.conversationId; if (-not ${'$'}uuidRx.IsMatch(${'$'}cid)) { continue }
                ${'$'}ws=NormPath ([string]${'$'}o.workspace)
                if (${'$'}ws -ne ${'$'}normCwd) { if (${'$'}ws -and -not ${'$'}ord.Contains(${'$'}cid)) { [void]${'$'}other.Add(${'$'}cid) }; continue }
                [void]${'$'}other.Remove(${'$'}cid)
                ${'$'}d=([string]${'$'}o.display).Trim()
                if (${'$'}d) { if (-not ${'$'}hp.ContainsKey(${'$'}cid)) { ${'$'}hp[${'$'}cid]=[Collections.Generic.List[string]]::new() }; if (${'$'}hp[${'$'}cid].Count -lt 6) { ${'$'}hp[${'$'}cid].Add(${'$'}d) } }
                if (-not ${'$'}ord.Contains(${'$'}cid) -and ${'$'}ord.Count -lt 16) {
                    ${'$'}st=ResAgy ${'$'}cid; if (${'$'}st -and (${'$'}st.size -gt 0 -or ${'$'}walM.ContainsKey(${'$'}cid))) { ${'$'}ord[${'$'}cid]=${'$'}st }
                }
            }
        }
        ${'$'}ew=@(${'$'}walIds|Where-Object { -not ${'$'}ord.Contains(${'$'}_) -and -not ${'$'}other.Contains(${'$'}_) })
        if (${'$'}ew.Count -gt 0) { foreach (${'$'}p in (FiltAgy ${'$'}ew)) { if (-not ${'$'}ord.Contains(${'$'}p[0])) { ${'$'}ord[${'$'}p[0]]=${'$'}p[1] } } }
        if (${'$'}ord.Count -eq 0) {
            ${'$'}rd=@(${'$'}dbIds|Where-Object { -not ${'$'}walM.ContainsKey(${'$'}_) -and -not ${'$'}other.Contains(${'$'}_) })
            if (${'$'}rd.Count -gt 0) { foreach (${'$'}p in (FiltAgy ${'$'}rd)) { if (-not ${'$'}ord.Contains(${'$'}p[0])) { ${'$'}ord[${'$'}p[0]]=${'$'}p[1] } } }
        }
        if (${'$'}ord.Count -eq 0) {
            ${'$'}bd=Join-Path ${'$'}agyRoot 'brain'
            if (Test-Path -LiteralPath ${'$'}bd -PathType Container) {
                ${'$'}bu=@([IO.DirectoryInfo]::new(${'$'}bd).EnumerateDirectories()|Where-Object { ${'$'}uuidRx.IsMatch(${'$'}_.Name) -and -not ${'$'}walM.ContainsKey(${'$'}_.Name) -and -not ${'$'}dbM.ContainsKey(${'$'}_.Name) }|ForEach-Object { ${'$'}_.Name })
                if (${'$'}bu.Count -gt 0) { foreach (${'$'}p in (FiltAgy ${'$'}bu)) { if (-not ${'$'}ord.Contains(${'$'}p[0])) { ${'$'}ord[${'$'}p[0]]=${'$'}p[1] } } }
            }
        }
        if (${'$'}ord.Count -eq 1) {
            foreach (${'$'}k in ${'$'}ord.Keys) { ${'$'}st=${'$'}ord[${'$'}k]; ${'$'}loc=@{sessionId=${'$'}k;path=${'$'}st.sftp;fileSize=${'$'}st.size}; break }
        } elseif (${'$'}ord.Count -gt 1) {
            ${'$'}presDir=Join-Path ${'$'}agyRoot 'presence'
            ${'$'}hasPres=Test-Path -LiteralPath ${'$'}presDir -PathType Container
            ${'$'}top=@(${'$'}ord.GetEnumerator()|Sort-Object { -${'$'}_.Value.mtime }|Select-Object -First 10)
            ${'$'}best=${'$'}top[0]; ${'$'}bestScore=[int]::MinValue; ${'$'}ups=@(${'$'}hints.userPrompts); ${'$'}hasAnch=(${'$'}ups.Count -gt 0 -or @(${'$'}hints.assistantAnchors).Count -gt 0)
            for (${'$'}ri=0;${'$'}ri -lt ${'$'}top.Count;${'$'}ri++) {
                ${'$'}cid=${'$'}top[${'$'}ri].Key; ${'$'}st=${'$'}top[${'$'}ri].Value; ${'$'}sc=[Math]::Max(0,30-${'$'}ri*3)
                if (${'$'}hasPres) {
                    ${'$'}lp=Join-Path ${'$'}presDir "${'$'}cid.lock"
                    if (-not (Test-Path -LiteralPath ${'$'}lp -PathType Leaf)) { ${'$'}sc-=220 }
                    else {
                        try { ${'$'}fs=[IO.File]::Open(${'$'}lp,[IO.FileMode]::Open,[IO.FileAccess]::Read,[IO.FileShare]::Read); ${'$'}fs.Dispose(); ${'$'}sc-=220 }
                        catch [IO.IOException] { ${'$'}sc+=300 }
                        catch { if (${'$'}walM.ContainsKey(${'$'}cid)) { ${'$'}sc+=150 } }
                    }
                } elseif (${'$'}walM.ContainsKey(${'$'}cid)) { ${'$'}sc+=150 }
                if (${'$'}claimed.Contains(${'$'}st.sftp) -or ${'$'}claimed.Contains((NormPath ${'$'}st.path))) { ${'$'}sc-=180 }
                ${'$'}mp=[Collections.Generic.HashSet[int]]::new()
                ${'$'}hlist=if (${'$'}hp.ContainsKey(${'$'}cid)) { @(${'$'}hp[${'$'}cid]|ForEach-Object { NormText ${'$'}_ }) } else { @() }
                if (${'$'}hlist.Count -gt 0 -and ${'$'}ups.Count -gt 0) {
                    for (${'$'}pi=0;${'$'}pi -lt ${'$'}ups.Count;${'$'}pi++) {
                        ${'$'}np=NormText ([string]${'$'}ups[${'$'}pi])
                        if (${'$'}np.Length -ge 6) {
                            ${'$'}hit=${'$'}false; foreach (${'$'}h in ${'$'}hlist) { if (${'$'}h.Contains(${'$'}np) -or (${'$'}h.Length -ge 6 -and ${'$'}np.Contains(${'$'}h))) { ${'$'}hit=${'$'}true; break } }
                            if (${'$'}hit) { ${'$'}sc+=if(${'$'}pi -eq 0){520}else{260}; [void]${'$'}mp.Add(${'$'}pi) }
                        } elseif (${'$'}np.Length -ge 2 -and ${'$'}np.Length -le 5) {
                            if (${'$'}hlist[0] -eq ${'$'}np) { ${'$'}sc+=if(${'$'}pi -eq 0){90}else{30}; [void]${'$'}mp.Add(${'$'}pi) }
                        }
                    }
                }
                if (${'$'}hasAnch) {
                    ${'$'}fb=if (${'$'}st.name.Equals('transcript.jsonl',[StringComparison]::OrdinalIgnoreCase)) { Join-Path ([IO.Path]::GetDirectoryName(${'$'}st.path)) 'transcript_full.jsonl' } else { '' }
                    ${'$'}sc+=ScoreTail ${'$'}st.path ${'$'}hints ${'$'}mp ${'$'}fb
                }
                if (${'$'}sc -gt ${'$'}bestScore -or (${'$'}sc -eq ${'$'}bestScore -and ${'$'}st.mtime -gt ${'$'}best.Value.mtime)) { ${'$'}bestScore=${'$'}sc; ${'$'}best=${'$'}top[${'$'}ri] }
            }
            ${'$'}loc=@{sessionId=${'$'}best.Key;path=${'$'}best.Value.sftp;fileSize=${'$'}best.Value.size}
        }
    }
} elseif (${'$'}req.agent -eq 'codex') {
    if (${'$'}normCwd) {
        ${'$'}cDir=Join-Path ${'$'}homeDir '.codex'; ${'$'}sDir=Join-Path ${'$'}cDir 'sessions'
        ${'$'}rtTitle=[string]${'$'}hints.terminalTitle; if (${'$'}rtTitle -and ${'$'}rtTitle.Contains(' | ')) { ${'$'}rtTitle=${'$'}rtTitle.Substring(0,${'$'}rtTitle.LastIndexOf(' | ')) }
        ${'$'}nTitle=NormText ${'$'}rtTitle; ${'$'}tById=@{}; ${'$'}tMatch=[Collections.Generic.List[object]]::new(); ${'$'}seen=[Collections.Generic.HashSet[string]]::new()
        ${'$'}idxP=Join-Path ${'$'}cDir 'session_index.jsonl'
        if (Test-Path -LiteralPath ${'$'}idxP -PathType Leaf) {
            ${'$'}rt=ReadTail ${'$'}idxP 262144; ${'$'}lines=DecodeLines ${'$'}rt[0] (${'$'}rt[1] -gt 0)
            for (${'$'}i=${'$'}lines.Length-1;${'$'}i -ge 0;${'$'}i--) {
                ${'$'}ln=${'$'}lines[${'$'}i].Trim(); if (-not ${'$'}ln) { continue }
                try { ${'$'}o=${'$'}ln|ConvertFrom-Json } catch { continue }
                ${'$'}tid=([string]${'$'}o.id).Trim(); if (-not ${'$'}tid) { continue }
                ${'$'}tn=([string]${'$'}o.thread_name).Trim()
                if (${'$'}tn) {
                    if (-not ${'$'}tById.ContainsKey(${'$'}tid)) { ${'$'}tById[${'$'}tid]=${'$'}tn }
                    if (${'$'}nTitle.Length -ge 2 -and ${'$'}tMatch.Count -lt 8) {
                        ${'$'}nt=NormText ${'$'}tn
                        if (${'$'}nt -and (${'$'}nt -eq ${'$'}nTitle -or (${'$'}nTitle.Length -ge 6 -and (${'$'}nt.Contains(${'$'}nTitle) -or ${'$'}nTitle.Contains(${'$'}nt))))) {
                            if (${'$'}seen.Add(${'$'}tid)) { ${'$'}tMatch.Add(@(${'$'}tid,([string]${'$'}o.updated_at).Trim())) }
                        }
                    }
                }
            }
        }
        ${'$'}cByPath=[ordered]@{}
        foreach (${'$'}tm in ${'$'}tMatch) {
            ${'$'}tid=${'$'}tm[0]; ${'$'}upd=${'$'}tm[1]
            if (${'$'}upd.Length -ge 10) {
                try {
                    ${'$'}dt=[DateTime]::ParseExact(${'$'}upd.Substring(0,10),'yyyy-MM-dd',[Globalization.CultureInfo]::InvariantCulture)
                    foreach (${'$'}delta in @(1,0,-1)) {
                        ${'$'}d=${'$'}dt.AddDays(${'$'}delta); ${'$'}dd=Join-Path ${'$'}sDir ("{0:0000}\{1:00}\{2:00}" -f ${'$'}d.Year,${'$'}d.Month,${'$'}d.Day)
                        if (Test-Path -LiteralPath ${'$'}dd -PathType Container) {
                            ${'$'}hit=[IO.DirectoryInfo]::new(${'$'}dd).EnumerateFiles()|Where-Object { ${'$'}_.Name.EndsWith("-${'$'}tid.jsonl") -or ${'$'}_.Name -eq "${'$'}tid.jsonl" }|Select-Object -First 1
                            if (${'$'}hit) { ${'$'}sp=ToSftpPath ${'$'}hit.FullName; if (-not ${'$'}cByPath.Contains(${'$'}sp)) { ${'$'}cByPath[${'$'}sp]=@{path=${'$'}hit.FullName;sftp=${'$'}sp;name=${'$'}hit.Name;size=${'$'}hit.Length;mtime=(MtimeSec ${'$'}hit)} }; break }
                        }
                    }
                } catch {}
            }
        }
        ${'$'}coll=[Collections.Generic.List[object]]::new()
        if (Test-Path -LiteralPath ${'$'}sDir -PathType Container) {
            ${'$'}sdi=[IO.DirectoryInfo]::new(${'$'}sDir)
            foreach (${'$'}f in (${'$'}sdi.EnumerateFiles('*.jsonl')|Sort-Object LastWriteTimeUtc -Descending)) {
                ${'$'}coll.Add(@{path=${'$'}f.FullName;sftp=(ToSftpPath ${'$'}f.FullName);name=${'$'}f.Name;size=${'$'}f.Length;mtime=(MtimeSec ${'$'}f)})
                if (${'$'}coll.Count -ge 240) { break }
            }
            if (${'$'}coll.Count -lt 240) {
                :outer foreach (${'$'}y in (${'$'}sdi.EnumerateDirectories()|Sort-Object Name -Descending)) {
                    foreach (${'$'}m in (${'$'}y.EnumerateDirectories()|Sort-Object Name -Descending)) {
                        foreach (${'$'}d in (${'$'}m.EnumerateDirectories()|Sort-Object Name -Descending)) {
                            foreach (${'$'}f in ${'$'}d.EnumerateFiles('rollout-*.jsonl')) {
                                ${'$'}coll.Add(@{path=${'$'}f.FullName;sftp=(ToSftpPath ${'$'}f.FullName);name=${'$'}f.Name;size=${'$'}f.Length;mtime=(MtimeSec ${'$'}f)})
                                if (${'$'}coll.Count -ge 240) { break outer }
                            }
                        }
                    }
                }
            }
        }
        foreach (${'$'}f in (${'$'}coll|Sort-Object { -${'$'}_.mtime }|Select-Object -First 40)) { if (-not ${'$'}cByPath.Contains(${'$'}f.sftp)) { ${'$'}cByPath[${'$'}f.sftp]=${'$'}f } }
        ${'$'}matches=[Collections.Generic.List[object]]::new()
        foreach (${'$'}f in (${'$'}cByPath.Values|Select-Object -First 32)) {
            ${'$'}fb=ReadHead ${'$'}f.path 4096; if (${'$'}fb.Length -eq 0) { continue }
            ${'$'}nl=[Array]::IndexOf(${'$'}fb,[byte]10); ${'$'}sid=''; ${'$'}mcwd=''
            if (${'$'}nl -ge 0 -or ${'$'}f.size -le 4096) {
                ${'$'}len=if(${'$'}nl -ge 0){${'$'}nl}else{${'$'}fb.Length}
                try { ${'$'}o=(${'$'}utf8.GetString(${'$'}fb,0,${'$'}len).TrimStart([char]0xFEFF).Trim()|ConvertFrom-Json); if (${'$'}o.type -eq 'session_meta' -and ${'$'}o.payload) { ${'$'}mcwd=[string]${'$'}o.payload.cwd; ${'$'}sid=[string]${'$'}o.payload.id; if (-not ${'$'}sid) { ${'$'}sid=[string]${'$'}o.payload.session_id } } } catch {}
            } else {
                ${'$'}pre=${'$'}utf8.GetString(${'$'}fb).TrimStart([char]0xFEFF)
                if (${'$'}codexTypeRx.IsMatch(${'$'}pre.Substring(0,[Math]::Min(512,${'$'}pre.Length)))) {
                    ${'$'}cm=${'$'}codexCwdRx.Match(${'$'}pre)
                    if (${'$'}cm.Success) {
                        ${'$'}mcwd=(('"' + ${'$'}cm.Groups[1].Value + '"')|ConvertFrom-Json)
                        ${'$'}im=${'$'}codexIdRx.Match(${'$'}pre); if (${'$'}im.Success) { ${'$'}sid=(('"' + ${'$'}im.Groups[1].Value + '"')|ConvertFrom-Json) }
                    }
                }
                if (-not ${'$'}mcwd) {
                    ${'$'}full=ReadHead ${'$'}f.path 262144; ${'$'}fnl=[Array]::IndexOf(${'$'}full,[byte]10); ${'$'}flen=if(${'$'}fnl -ge 0){${'$'}fnl}else{${'$'}full.Length}
                    try { ${'$'}o=(${'$'}utf8.GetString(${'$'}full,0,${'$'}flen).TrimStart([char]0xFEFF).Trim()|ConvertFrom-Json); if (${'$'}o.type -eq 'session_meta' -and ${'$'}o.payload) { ${'$'}mcwd=[string]${'$'}o.payload.cwd; ${'$'}sid=[string]${'$'}o.payload.id; if (-not ${'$'}sid) { ${'$'}sid=[string]${'$'}o.payload.session_id } } } catch {}
                }
            }
            if (${'$'}mcwd -and (NormPath ${'$'}mcwd) -eq ${'$'}normCwd) {
                if (-not ${'$'}sid) { ${'$'}sid=[IO.Path]::GetFileNameWithoutExtension(${'$'}f.name) }
                ${'$'}matches.Add(@(${'$'}sid,${'$'}f))
            }
        }
        if (${'$'}matches.Count -eq 1) { ${'$'}loc=@{sessionId=${'$'}matches[0][0];path=${'$'}matches[0][1].sftp;fileSize=${'$'}matches[0][1].size} }
        elseif (${'$'}matches.Count -gt 1) {
            ${'$'}topM=@(${'$'}matches|Select-Object -First 12); ${'$'}best=${'$'}topM[0]; ${'$'}bestScore=[int]::MinValue
            ${'$'}hasAnch=(@(${'$'}hints.userPrompts).Count -gt 0 -or @(${'$'}hints.assistantAnchors).Count -gt 0)
            for (${'$'}i=0;${'$'}i -lt ${'$'}topM.Count;${'$'}i++) {
                ${'$'}sid=${'$'}topM[${'$'}i][0]; ${'$'}f=${'$'}topM[${'$'}i][1]; ${'$'}sc=[Math]::Max(0,30-${'$'}i*3)
                if (${'$'}claimed.Contains(${'$'}f.sftp) -or ${'$'}claimed.Contains((NormPath ${'$'}f.path))) { ${'$'}sc-=180 }
                ${'$'}nt=if (${'$'}tById.ContainsKey(${'$'}sid)) { NormText ${'$'}tById[${'$'}sid] } else { '' }
                if (${'$'}nTitle.Length -ge 2 -and ${'$'}nt) {
                    if (${'$'}nt -eq ${'$'}nTitle) { ${'$'}sc+=650 }
                    elseif (${'$'}nTitle.Length -ge 6 -and (${'$'}nt.Contains(${'$'}nTitle) -or ${'$'}nTitle.Contains(${'$'}nt))) { ${'$'}sc+=380 }
                }
                if (${'$'}hasAnch) { ${'$'}sc+=ScoreTail ${'$'}f.path ${'$'}hints ([Collections.Generic.HashSet[int]]::new()) '' }
                if (${'$'}sc -gt ${'$'}bestScore -or (${'$'}sc -eq ${'$'}bestScore -and ${'$'}f.mtime -gt ${'$'}best[1].mtime)) { ${'$'}bestScore=${'$'}sc; ${'$'}best=${'$'}topM[${'$'}i] }
            }
            ${'$'}loc=@{sessionId=${'$'}best[0];path=${'$'}best[1].sftp;fileSize=${'$'}best[1].size}
        }
    }
} elseif (${'$'}req.agent -eq 'claude') {
    ${'$'}cRoot=Join-Path ${'$'}homeDir '.claude'; ${'$'}pDir=Join-Path ${'$'}cRoot 'projects'
    if (${'$'}req.pid -and [int64]${'$'}req.pid -gt 0) {
        ${'$'}pf=Join-Path ${'$'}cRoot "sessions\$(${'$'}req.pid).json"
        if (Test-Path -LiteralPath ${'$'}pf -PathType Leaf) {
            ${'$'}pfi=[IO.FileInfo]::new(${'$'}pf)
            if (${'$'}pfi.Length -ge 1 -and ${'$'}pfi.Length -le 65536) {
                try { ${'$'}sid=[string]((Get-Content -LiteralPath ${'$'}pf -Raw -Encoding UTF8|ConvertFrom-Json).sessionId) } catch { ${'$'}sid='' }
                if (${'$'}sid -and (Test-Path -LiteralPath ${'$'}pDir -PathType Container)) {
                    foreach (${'$'}d in [IO.DirectoryInfo]::new(${'$'}pDir).EnumerateDirectories()) {
                        ${'$'}hf=Join-Path ${'$'}d.FullName "${'$'}sid.jsonl"
                        if (Test-Path -LiteralPath ${'$'}hf -PathType Leaf) { ${'$'}hfi=[IO.FileInfo]::new(${'$'}hf); ${'$'}loc=@{sessionId=${'$'}sid;path=(ToSftpPath ${'$'}hf);fileSize=${'$'}hfi.Length}; break }
                    }
                }
            }
        }
    }
    if (-not ${'$'}loc -and ${'$'}normCwd) {
        ${'$'}nc=${'$'}rawCwd.Trim(); if (${'$'}nc.Length -ge 3 -and (${'$'}nc[0] -eq '/' -or ${'$'}nc[0] -eq '\') -and [char]::IsLetter(${'$'}nc[1]) -and ${'$'}nc[2] -eq ':') { ${'$'}nc=${'$'}nc.Substring(1) }
        ${'$'}sb=[Text.StringBuilder]::new(${'$'}nc.Length); foreach (${'$'}ch in ${'$'}nc.ToCharArray()) { [void]${'$'}sb.Append($(if([char]::IsLetterOrDigit(${'$'}ch)){${'$'}ch}else{'-'})) }
        ${'$'}pd=Join-Path ${'$'}pDir ${'$'}sb.ToString()
        if (Test-Path -LiteralPath ${'$'}pd -PathType Container) {
            ${'$'}jsonls=@([IO.DirectoryInfo]::new(${'$'}pd).EnumerateFiles('*.jsonl')|Sort-Object LastWriteTimeUtc -Descending|ForEach-Object { @{path=${'$'}_.FullName;sftp=(ToSftpPath ${'$'}_.FullName);name=${'$'}_.Name;size=${'$'}_.Length;mtime=(MtimeSec ${'$'}_)} })
            if (${'$'}jsonls.Count -gt 0) {
                ${'$'}bySid=@{}; foreach (${'$'}f in ${'$'}jsonls) { ${'$'}bySid[[IO.Path]::GetFileNameWithoutExtension(${'$'}f.name)]=${'$'}f }
                ${'$'}ord=[ordered]@{}; ${'$'}hp=@{}
                ${'$'}histP=Join-Path ${'$'}cRoot 'history.jsonl'
                if (Test-Path -LiteralPath ${'$'}histP -PathType Leaf) {
                    ${'$'}rt=ReadTail ${'$'}histP 131072; ${'$'}lines=DecodeLines ${'$'}rt[0] (${'$'}rt[1] -gt 0)
                    for (${'$'}i=${'$'}lines.Length-1;${'$'}i -ge 0;${'$'}i--) {
                        ${'$'}ln=${'$'}lines[${'$'}i].Trim(); if (-not ${'$'}ln) { continue }
                        try { ${'$'}o=${'$'}ln|ConvertFrom-Json } catch { continue }
                        ${'$'}sid=[string]${'$'}o.sessionId
                        if ((NormPath ([string]${'$'}o.project)) -eq ${'$'}normCwd -and ${'$'}sid -and ${'$'}bySid.ContainsKey(${'$'}sid)) {
                            ${'$'}d=([string]${'$'}o.display).Trim()
                            if (${'$'}d) { if (-not ${'$'}hp.ContainsKey(${'$'}sid)) { ${'$'}hp[${'$'}sid]=[Collections.Generic.List[string]]::new() }; if (${'$'}hp[${'$'}sid].Count -lt 6) { ${'$'}hp[${'$'}sid].Add(${'$'}d) } }
                            if (-not ${'$'}ord.Contains(${'$'}sid) -and ${'$'}ord.Count -lt 10) { ${'$'}ord[${'$'}sid]=${'$'}bySid[${'$'}sid] }
                        }
                    }
                }
                foreach (${'$'}f in ${'$'}jsonls) { ${'$'}sid=[IO.Path]::GetFileNameWithoutExtension(${'$'}f.name); if (-not ${'$'}ord.Contains(${'$'}sid) -and ${'$'}ord.Count -lt 10) { ${'$'}ord[${'$'}sid]=${'$'}f } }
                ${'$'}ups=@(${'$'}hints.userPrompts); ${'$'}hasAnch=(${'$'}ups.Count -gt 0 -or @(${'$'}hints.assistantAnchors).Count -gt 0)
                if (${'$'}ord.Count -eq 1 -or (-not ${'$'}hasAnch -and ${'$'}claimed.Count -eq 0)) {
                    foreach (${'$'}k in ${'$'}ord.Keys) { ${'$'}f=${'$'}ord[${'$'}k]; ${'$'}loc=@{sessionId=${'$'}k;path=${'$'}f.sftp;fileSize=${'$'}f.size}; break }
                } else {
                    ${'$'}top=@(${'$'}ord.GetEnumerator()|Sort-Object { -${'$'}_.Value.mtime }|Select-Object -First 10)
                    ${'$'}best=${'$'}top[0]; ${'$'}bestScore=[int]::MinValue
                    for (${'$'}i=0;${'$'}i -lt ${'$'}top.Count;${'$'}i++) {
                        ${'$'}sid=${'$'}top[${'$'}i].Key; ${'$'}f=${'$'}top[${'$'}i].Value; ${'$'}sc=[Math]::Max(0,30-${'$'}i*3)
                        if (${'$'}claimed.Contains(${'$'}f.sftp) -or ${'$'}claimed.Contains((NormPath ${'$'}f.path))) { ${'$'}sc-=180 }
                        ${'$'}mp=[Collections.Generic.HashSet[int]]::new()
                        ${'$'}hlist=if (${'$'}hp.ContainsKey(${'$'}sid)) { @(${'$'}hp[${'$'}sid]|ForEach-Object { NormText ${'$'}_ }) } else { @() }
                        if (${'$'}hlist.Count -gt 0 -and ${'$'}ups.Count -gt 0) {
                            for (${'$'}pi=0;${'$'}pi -lt ${'$'}ups.Count;${'$'}pi++) {
                                ${'$'}np=NormText ([string]${'$'}ups[${'$'}pi])
                                if (${'$'}np.Length -ge 6) {
                                    ${'$'}hit=${'$'}false; foreach (${'$'}h in ${'$'}hlist) { if (${'$'}h.Contains(${'$'}np) -or (${'$'}h.Length -ge 6 -and ${'$'}np.Contains(${'$'}h))) { ${'$'}hit=${'$'}true; break } }
                                    if (${'$'}hit) { ${'$'}sc+=if(${'$'}pi -eq 0){520}else{260}; [void]${'$'}mp.Add(${'$'}pi) }
                                }
                            }
                        }
                        if (${'$'}hasAnch) { ${'$'}sc+=ScoreTail ${'$'}f.path ${'$'}hints ${'$'}mp '' }
                        if (${'$'}sc -gt ${'$'}bestScore -or (${'$'}sc -eq ${'$'}bestScore -and ${'$'}f.mtime -gt ${'$'}best.Value.mtime)) { ${'$'}bestScore=${'$'}sc; ${'$'}best=${'$'}top[${'$'}i] }
                    }
                    ${'$'}loc=@{sessionId=${'$'}best.Key;path=${'$'}best.Value.sftp;fileSize=${'$'}best.Value.size}
                }
            }
        }
    }
}
[Console]::Out.WriteLine((@{ok=${'$'}true;location=${'$'}loc}|ConvertTo-Json -Compress -Depth 4))
""".trimIndent()

    private val WINDOWS_SCRIPT_B64: String =
        Base64.getEncoder().encodeToString(WINDOWS_POWERSHELL_SCRIPT.toByteArray(StandardCharsets.UTF_8))
}
