#!/usr/bin/env bash
set -euo pipefail

if [[ "${EUID}" -ne 0 ]]; then
  echo "Run as root." >&2
  exit 1
fi

APP_DIR="${1:-/opt/campus-warning-system}"
PYTHON_PREFIX="${PYTHON_PREFIX:-/opt/python-3.11}"
PYTHON_VERSION="${PYTHON_VERSION:-3.11.9}"
PYTHON_TARBALL="Python-${PYTHON_VERSION}.tgz"
PYTHON_SOURCE_DIR="/usr/local/src/Python-${PYTHON_VERSION}"
PYTHON_DOWNLOAD_URL="${PYTHON_DOWNLOAD_URL:-https://www.python.org/ftp/python/${PYTHON_VERSION}/${PYTHON_TARBALL}}"
MINICONDA_HOME="${MINICONDA_HOME:-/opt/miniconda3}"
MINICONDA_INSTALLER="${MINICONDA_INSTALLER:-Miniconda3-latest-Linux-x86_64.sh}"
MINICONDA_INSTALLER_URL="${MINICONDA_INSTALLER_URL:-https://repo.anaconda.com/miniconda/${MINICONDA_INSTALLER}}"
MINICONDA_INSTALLER_PATH="/usr/local/src/${MINICONDA_INSTALLER}"
MINICONDA_COMPAT_INSTALLER="${MINICONDA_COMPAT_INSTALLER:-Miniconda3-py311_24.1.2-0-Linux-x86_64.sh}"
MINICONDA_COMPAT_INSTALLER_URL="${MINICONDA_COMPAT_INSTALLER_URL:-https://repo.anaconda.com/miniconda/${MINICONDA_COMPAT_INSTALLER}}"
MINICONDA_COMPAT_INSTALLER_PATH="/usr/local/src/${MINICONDA_COMPAT_INSTALLER}"
VENV_DIR="$APP_DIR/.venv"
ENV_DIR="/etc/campus-warning"
ENV_FILE="$ENV_DIR/server-b.env"
SERVICE_FILE="/etc/systemd/system/campus-warning-fastapi.service"
PIP_INDEX_URL="${PIP_INDEX_URL:-https://pypi.org/simple}"
PIP_EXTRA_ARGS="${PIP_EXTRA_ARGS:---trusted-host pypi.org --trusted-host files.pythonhosted.org}"
USE_MINICONDA_FALLBACK="${USE_MINICONDA_FALLBACK:-1}"

python_bin() {
  if [[ -x "$PYTHON_PREFIX/bin/python3.11" ]]; then
    echo "$PYTHON_PREFIX/bin/python3.11"
    return 0
  fi

  if [[ -x "$PYTHON_PREFIX/bin/python" ]]; then
    echo "$PYTHON_PREFIX/bin/python"
    return 0
  fi

  return 1
}

ensure_command() {
  if ! command -v "$1" >/dev/null 2>&1; then
    yum install -y "$2"
  fi
}

install_build_dependencies() {
  yum install -y \
    gcc \
    make \
    wget \
    tar \
    xz \
    zlib-devel \
    bzip2-devel \
    libffi-devel \
    readline-devel \
    sqlite-devel \
    xz-devel \
    findutils

  if yum list available openssl11-devel 2>/dev/null | grep -q '^openssl11-devel'; then
    yum install -y openssl11 openssl11-devel
  else
    return 1
  fi

  return 0
}

download_file() {
  local url="$1"
  local output="$2"

  if command -v curl >/dev/null 2>&1; then
    curl -k -L --fail -o "$output" "$url"
    return 0
  fi

  wget --no-check-certificate -O "$output" "$url"
}

build_python_from_source() {
  local pybin
  if pybin="$(python_bin)"; then
    return
  fi

  mkdir -p /usr/local/src
  if [[ ! -f "/usr/local/src/$PYTHON_TARBALL" ]]; then
    download_file "$PYTHON_DOWNLOAD_URL" "/usr/local/src/$PYTHON_TARBALL"
  fi

  rm -rf "$PYTHON_SOURCE_DIR"
  tar -C /usr/local/src -xzf "/usr/local/src/$PYTHON_TARBALL"
  pushd "$PYTHON_SOURCE_DIR" >/dev/null
  CPPFLAGS="-I/usr/include/openssl11" \
  LDFLAGS="-L/usr/lib64/openssl11" \
  ./configure --prefix="$PYTHON_PREFIX" --with-ensurepip=install
  make -j"$(nproc)"
  make install
  popd >/dev/null
}

install_miniconda_runtime() {
  local conda_bin="$MINICONDA_HOME/bin/conda"
  local installer_log="/tmp/miniconda-installer.log"

  mkdir -p /usr/local/src
  if [[ ! -x "$conda_bin" ]]; then
    download_file "$MINICONDA_INSTALLER_URL" "$MINICONDA_INSTALLER_PATH"

    if ! bash "$MINICONDA_INSTALLER_PATH" -b -p "$MINICONDA_HOME" >"$installer_log" 2>&1; then
      if grep -q "GLIBC >=2.28" "$installer_log"; then
        echo "Latest Miniconda requires newer glibc, retrying with a CentOS 7 compatible installer."
        download_file "$MINICONDA_COMPAT_INSTALLER_URL" "$MINICONDA_COMPAT_INSTALLER_PATH"
        bash "$MINICONDA_COMPAT_INSTALLER_PATH" -b -p "$MINICONDA_HOME"
      else
        cat "$installer_log" >&2
        exit 1
      fi
    fi
  fi

  "$conda_bin" config --system --set ssl_verify false
  "$conda_bin" create -y -p "$PYTHON_PREFIX" python=3.11
}

install_python_runtime() {
  if python_bin >/dev/null 2>&1; then
    return
  fi

  if install_build_dependencies; then
    build_python_from_source
    return
  fi

  if [[ "$USE_MINICONDA_FALLBACK" != "1" ]]; then
    echo "openssl11-devel is unavailable and Miniconda fallback is disabled." >&2
    exit 1
  fi

  echo "openssl11-devel is unavailable, falling back to Miniconda-managed Python 3.11."
  install_miniconda_runtime
}

create_virtualenv() {
  local pybin
  pybin="$(python_bin)"
  "$pybin" -m venv "$VENV_DIR"
  "$VENV_DIR/bin/pip" install --upgrade pip
  "$VENV_DIR/bin/pip" install --index-url "$PIP_INDEX_URL" $PIP_EXTRA_ARGS -r "$APP_DIR/requirements-fastapi.txt"
}

install_runtime_files() {
  mkdir -p "$ENV_DIR"
  if [[ ! -f "$ENV_FILE" ]]; then
    install -m 0644 "$APP_DIR/deploy/server-b.env.example" "$ENV_FILE"
  fi

  chmod 0755 "$APP_DIR/deploy/start_server_b.sh"
  chmod 0755 "$APP_DIR/deploy/start_server_b_3_processors.sh"
  install -m 0644 "$APP_DIR/deploy/campus-warning-fastapi.service" "$SERVICE_FILE"
  systemctl daemon-reload
  systemctl enable campus-warning-fastapi.service
}

open_firewall() {
  if systemctl is-active --quiet firewalld; then
    firewall-cmd --permanent --add-port=3001/tcp
    firewall-cmd --permanent --add-port=3002/tcp
    firewall-cmd --permanent --add-port=3003/tcp
    firewall-cmd --reload
  fi
}

start_service() {
  systemctl restart campus-warning-fastapi.service
  systemctl --no-pager --full status campus-warning-fastapi.service
}

if [[ ! -d "$APP_DIR" ]]; then
  echo "Application directory does not exist: $APP_DIR" >&2
  exit 1
fi

ensure_command curl curl
install_python_runtime
create_virtualenv
install_runtime_files
open_firewall
start_service

echo "Server B setup complete."
echo "FastAPI dashboard should be reachable at http://$(hostname -I | awk '{print $1}'):3001/"
