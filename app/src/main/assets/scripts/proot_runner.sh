#!/bin/sh
# ==============================================================================
# Linex PRoot Runner
# Assembles the full PRoot invocation with optimal mount points, SysV IPC,
# link2symlink emulation, and isolated process sandboxing on Android.
# ==============================================================================

set -e

# Validate required variables
: "${ROOTFS_PATH:?ROOTFS_PATH is required}"
: "${TMP_PATH:?TMP_PATH is required}"
: "${PROOT_BIN:?PROOT_BIN is required}"
: "${BOOTSTRAP_DIR:?BOOTSTRAP_DIR is required}"

DISPLAY_NUM="${DISPLAY_NUM:-0}"
DISPLAY_WIDTH="${DISPLAY_WIDTH:-1920}"
DISPLAY_HEIGHT="${DISPLAY_HEIGHT:-1080}"
DPI_SCALING="${DPI_SCALING:-120}"

# Resolve original desktop start command
ORIGINAL_START_CMD="${START_CMD:-${START_COMMAND:-startxfce4}}"
export DESKTOP_START_CMD="$ORIGINAL_START_CMD"
START_CMD="/linex/container_init.sh"

echo "[Linex:PRoot] Constructing PRoot isolation boundary..."

# Ensure internal container script directory exists and is executable
IN_CONTAINER_DIR="$BOOTSTRAP_DIR/in_container"
mkdir -p "$IN_CONTAINER_DIR"
chmod 755 "$IN_CONTAINER_DIR" 2>/dev/null || true
chmod +x "$IN_CONTAINER_DIR"/*.sh 2>/dev/null || true

# Locate Config directory on host
CONFIG_DIR="${CONFIG_DIR:-${BOOTSTRAP_DIR%/scripts}/config}"
if [ ! -d "$CONFIG_DIR" ] && [ -d "$BOOTSTRAP_DIR/../config" ]; then
    CONFIG_DIR="$BOOTSTRAP_DIR/../config"
elif [ ! -d "$CONFIG_DIR" ] && [ -d "$BOOTSTRAP_DIR/config" ]; then
    CONFIG_DIR="$BOOTSTRAP_DIR/config"
fi

# Ensure /linex/config exists inside the bind mount
if [ -d "$CONFIG_DIR" ]; then
    mkdir -p "$IN_CONTAINER_DIR/config"
    cp -r "$CONFIG_DIR"/* "$IN_CONTAINER_DIR/config/" 2>/dev/null || true
fi

# Ensure host-side DNS and host files exist for bind-mounting
RESOLV_CONF="$TMP_PATH/resolv.conf"
HOSTS_FILE="$TMP_PATH/hosts"

if [ ! -f "$RESOLV_CONF" ]; then
    if [ -f "$CONFIG_DIR/resolv.conf" ]; then
        cp -f "$CONFIG_DIR/resolv.conf" "$RESOLV_CONF"
    else
        cat << 'EOF' > "$RESOLV_CONF"
nameserver 1.1.1.1
nameserver 8.8.8.8
nameserver 8.8.4.4
options timeout:2 attempts:3
EOF
    fi
fi

if [ ! -f "$HOSTS_FILE" ]; then
    if [ -f "$CONFIG_DIR/hosts" ]; then
        cp -f "$CONFIG_DIR/hosts" "$HOSTS_FILE"
    else
        cat << 'EOF' > "$HOSTS_FILE"
127.0.0.1   localhost localhost.localdomain linex
::1         localhost ip6-localhost ip6-loopback
EOF
    fi
fi

# Build PRoot Argument List
PROOT_ARGS=""

# 1. Root and rootfs specification
PROOT_ARGS="$PROOT_ARGS -0"
PROOT_ARGS="$PROOT_ARGS -r $ROOTFS_PATH"
PROOT_ARGS="$PROOT_ARGS -w /root"

# 2. Kernel and filesystem emulation flags
PROOT_ARGS="$PROOT_ARGS --kill-on-exit"
PROOT_ARGS="$PROOT_ARGS --link2symlink"
PROOT_ARGS="$PROOT_ARGS --sysvipc"

# 3. Core Android Virtual Filesystem Bind Mounts
PROOT_ARGS="$PROOT_ARGS -b /dev"
PROOT_ARGS="$PROOT_ARGS -b /proc"
PROOT_ARGS="$PROOT_ARGS -b /sys"

# 4. IPC, Temp, and Sockets
# Android's /dev is not writable by the app. Provide POSIX shared memory
# through a nested bind rather than trying to create /dev/shm inside the guest.
SHM_DIR="$TMP_PATH/shm"
mkdir -p "$SHM_DIR"
chmod 1777 "$SHM_DIR"
PROOT_ARGS="$PROOT_ARGS -b $TMP_PATH:/tmp"
if [ "${LINEX_DISPLAY_BACKEND:-rfb}" = "wayland" ]; then
    : "${LINEX_WAYLAND_DIR:?Missing Wayland socket directory}"
    mkdir -p "$TMP_PATH/linex-display"
    PROOT_ARGS="$PROOT_ARGS -b $LINEX_WAYLAND_DIR:/tmp/linex-display"
fi
PROOT_ARGS="$PROOT_ARGS -b $SHM_DIR:/dev/shm"
PROOT_ARGS="$PROOT_ARGS -b $RESOLV_CONF:/etc/resolv.conf"
PROOT_ARGS="$PROOT_ARGS -b $HOSTS_FILE:/etc/hosts"

# 5. Linex Runtime In-Container Tools
if [ "${LINEX_SESSION:-desktop}" != "shell" ]; then
    PROOT_ARGS="$PROOT_ARGS -b $IN_CONTAINER_DIR:/linex"
    if [ "${LINEX_SHARED_STORAGE:-0}" = "1" ]; then
        if [ -d "/sdcard" ] && [ -r "/sdcard" ]; then
            PROOT_ARGS="$PROOT_ARGS -b /sdcard:/sdcard"
        elif [ -d "/storage/emulated/0" ] && [ -r "/storage/emulated/0" ]; then
            PROOT_ARGS="$PROOT_ARGS -b /storage/emulated/0:/sdcard"
        fi
    fi
fi

# 7. Dynamic Extra Binds (passed from ContainerManager, e.g. custom mounts)
if [ -n "$EXTRA_BINDS" ]; then
    for bind in $EXTRA_BINDS; do
        PROOT_ARGS="$PROOT_ARGS -b $bind"
    done
fi

# 8. Set Up Environment for Container Processes
export PROOT_TMP_DIR="$TMP_PATH"
export HOME="/root"
export USER="root"
export LOGNAME="root"
export TERM="xterm-256color"
export LANG="C.UTF-8"
export LC_ALL="C.UTF-8"
export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
export DISPLAY=":${DISPLAY_NUM}"
if [ "${LINEX_DISPLAY_BACKEND:-rfb}" = "native_x11" ]; then
    export XAUTHORITY="/tmp/.linex-x11.auth"
fi
export PULSE_SERVER="tcp:127.0.0.1:4713"
export XDG_RUNTIME_DIR="/tmp/runtime-root"
export TMPDIR="/tmp"
export MOZ_FAKE_NO_SANDBOX="1"
export CHROME_DEVEL_SANDBOX=""
export QT_X11_NO_MITSHM="1"

if [ "${LINEX_DISPLAY_BACKEND:-rfb}" = "wayland" ]; then
    export WAYLAND_DISPLAY="/tmp/linex-display/wayland-0"
    export XDG_SESSION_TYPE="wayland"
    export MESA_LOADER_DRIVER_OVERRIDE="zink"
    export GALLIUM_DRIVER="zink"
    export LIBGL_KOPPER_DRI2="true"
    export TU_DEBUG="sysmem"
    export MOZ_ENABLE_WAYLAND="1"
    export GDK_BACKEND="wayland,x11"
    export QT_QPA_PLATFORM="wayland;xcb"
    export SDL_VIDEODRIVER="wayland,x11"
    export CLUTTER_BACKEND="wayland"
    unset LIBGL_ALWAYS_SOFTWARE
else
    export LIBGL_ALWAYS_SOFTWARE="1"
fi
export LINUXDROID_WIDTH="$DISPLAY_WIDTH"
export LINUXDROID_HEIGHT="$DISPLAY_HEIGHT"
export LINUXDROID_DPI="$DPI_SCALING"
export LINUXDROID_START_COMMAND="$DESKTOP_START_CMD"
export DESKTOP_START_CMD

echo "[Linex:PRoot] Spawning container with init script: /linex/container_init.sh (desktop command: $DESKTOP_START_CMD)"

# Execute PRoot passing execution to the in-container supervisor
# The bundled Termux executable requests libtalloc.so.2, while Android extracts
# JNI libraries under unversioned .so names. Resolve that SONAME explicitly.
: "${APP_LIB_DIR:?APP_LIB_DIR is required}"
HOST_LIB_DIR="$TMP_PATH/host-libs"
/system/bin/mkdir -p "$HOST_LIB_DIR"
/system/bin/ln -sf "$APP_LIB_DIR/libtalloc.so" "$HOST_LIB_DIR/libtalloc.so.2"
export LD_LIBRARY_PATH="$HOST_LIB_DIR:$APP_LIB_DIR"
export PROOT_LOADER="$APP_LIB_DIR/libloader.so"
export PROOT_LOADER_32="$APP_LIB_DIR/libloader32.so"

# The bundled PRoot binary is executable in nativeLibraryDir. Invoke it directly
# so argv[0] is PRoot itself and the first option (-0) is preserved.
if [ "${LINEX_SESSION:-desktop}" = "shell" ]; then
    unset DISPLAY WAYLAND_DISPLAY PULSE_SERVER LIBGL_ALWAYS_SOFTWARE
    export TERM=dumb
    exec "$PROOT_BIN" $PROOT_ARGS /bin/sh -c 'unset LD_LIBRARY_PATH LD_PRELOAD; exec /bin/sh -s'
fi
exec "$PROOT_BIN" $PROOT_ARGS /linex/container_init.sh
