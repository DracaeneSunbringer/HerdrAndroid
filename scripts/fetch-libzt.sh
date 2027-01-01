#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
PIN_FILE="${SCRIPT_DIR}/libzt.pin"

if [[ ! -f "${PIN_FILE}" ]]; then
    echo "ERROR: Missing libzt pin file: ${PIN_FILE}" >&2
    exit 1
fi

# shellcheck source=libzt.pin
source "${PIN_FILE}"

if [[ -z "${LIBZT_REPO:-}" || -z "${LIBZT_COMMIT:-}" ]]; then
    echo "ERROR: LIBZT_REPO and LIBZT_COMMIT must be defined in ${PIN_FILE}" >&2
    exit 1
fi

if [[ ! "${LIBZT_COMMIT}" =~ ^[0-9a-f]{40}$ ]]; then
    echo "ERROR: LIBZT_COMMIT must be a 40-character hex SHA, got: ${LIBZT_COMMIT}" >&2
    exit 1
fi

LIBZT_DIR="${REPO_ROOT}/third_party/libzt"
STAMP_FILE="${LIBZT_DIR}/.herdr_libzt_commit"

REQUIRED_FILES=(
    "${LIBZT_DIR}/include/ZeroTierSockets.h"
    "${LIBZT_DIR}/ext/ZeroTierOne/node/Node.cpp"
    "${LIBZT_DIR}/ext/lwip/src/core/init.c"
    "${LIBZT_DIR}/ext/lwip-contrib/ports/unix/port/sys_arch.c"
)

verify_required_files() {
    local missing=0
    for f in "${REQUIRED_FILES[@]}"; do
        if [[ ! -f "${f}" ]]; then
            echo "ERROR: Missing required libzt file: ${f}" >&2
            missing=1
        fi
    done
    return "${missing}"
}

if [[ -d "${LIBZT_DIR}/.git" && -f "${STAMP_FILE}" ]]; then
    current_head="$(git -C "${LIBZT_DIR}" rev-parse HEAD 2>/dev/null || true)"
    stamped_commit="$(cat "${STAMP_FILE}" 2>/dev/null || true)"
    if [[ "${current_head}" == "${LIBZT_COMMIT}" && "${stamped_commit}" == "${LIBZT_COMMIT}" ]] && verify_required_files 2>/dev/null; then
        echo "third_party/libzt is already at pinned commit ${LIBZT_COMMIT}."
        exit 0
    fi
fi

mkdir -p "$(dirname "${LIBZT_DIR}")"

if [[ ! -d "${LIBZT_DIR}/.git" ]]; then
    rm -rf "${LIBZT_DIR}"
    mkdir -p "${LIBZT_DIR}"
    git -C "${LIBZT_DIR}" init -q
    git -C "${LIBZT_DIR}" remote add origin "${LIBZT_REPO}"
else
    git -C "${LIBZT_DIR}" remote set-url origin "${LIBZT_REPO}"
fi

echo "Fetching pinned libzt commit ${LIBZT_COMMIT} from ${LIBZT_REPO}..."
git -C "${LIBZT_DIR}" fetch --depth 1 origin "${LIBZT_COMMIT}"
git -C "${LIBZT_DIR}" checkout --force "${LIBZT_COMMIT}"

REQUIRED_SUBMODULES=(
    "ext/ZeroTierOne"
    "ext/lwip"
    "ext/lwip-contrib"
)

if git -C "${LIBZT_DIR}" config --file .gitmodules --get-regexp '^submodule\..*\.path$' | grep -q ' ext/concurrentqueue$'; then
    REQUIRED_SUBMODULES+=("ext/concurrentqueue")
fi

echo "Updating required libzt submodules: ${REQUIRED_SUBMODULES[*]}..."
git -C "${LIBZT_DIR}" submodule sync -- "${REQUIRED_SUBMODULES[@]}"
git -C "${LIBZT_DIR}" submodule update --init --depth 1 -- "${REQUIRED_SUBMODULES[@]}"

verify_required_files
printf '%s\n' "${LIBZT_COMMIT}" > "${STAMP_FILE}"
echo "Successfully prepared third_party/libzt at ${LIBZT_COMMIT}."
