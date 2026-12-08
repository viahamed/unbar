# Android.mk for the tunnel bridge 2.21.0 (Unbar).
#
# Vendored, tag 2.21.0 (MIT — see the vendored tree's LICENSE file).
# Local changes to the vendored tree (1.0.5-beta48: this list replaces a
# stale "ONE local addition" note; the GSO removal and netif->mtu fixes
# were reverted in 1.0.10 and are not in it):
#  - src/hev-socks5-tunnel.c: QUIC / non-DNS UDP answered with ICMP(v6)
#    Port Unreachable (1.0.13, IPv6 1.0.37; set_reject_quic /
#    set_reject_non_dns_udp), every TUN packet counts toward the read
#    batch (1.0.41), netif input error log (1.0.14), rejected-UDP and
#    lwIP TCP diag counters + getters (1.0.5-beta36/38), reject-path
#    yield, IPv4 fragment check, contiguous-length parsing (1.0.5-beta48).
#  - src/hev-main.h, src/hev-socks5-tunnel.h: declarations for the above.
#  - src/hev-socks5-session-tcp.c/.h: splice_b writes capped to the send
#    window, read_finish only accepted bytes, ACK release clamped
#    (1.0.38); diagnostic logs (1.0.14/1.0.38); per-session EAGAIN stall
#    clock (1.0.5-beta48).
#  - src/hev-socks5-session-udp.c: fwd_f send failure + pool-drop logs
#    (1.0.38; warning only on a real error since 1.0.5-beta48).
#  - src/core/src/hev-socks5-udp.c: UDP-in-TCP send keeps -2 for a
#    yielder stop (1.0.5-beta48).
#  - src/core/src/hev-socks5-misc.c: 128 KiB SO_SNDBUF on the loopback
#    TCP socket (1.0.5-beta35).
#  - src/hev-tunnel-linux.c: short TUN write log (1.0.38).
#  - third-part/lwip/src/core/tcp_in.c: TCP input diag counters
#    (1.0.5-beta34/38).
#  - src/hev-jni.c / src/hev-jni.h: upstream's JNI binding, deleted
#    (1.0.5-beta48; see below).
#
# Builds the tunnel-bridge shared library plus a small JNI wrapper
# (hev-tunnel-jni) that exposes start/stop/stats to Kotlin. Uses ndk-build;
# see Application.mk for the ABIs and platform level.
#
# Upstream's own JNI binding (src/hev-jni.c) is not used: it binds to the
# fixed class hev.htproxy.TProxyService and takes a config file path.
# Unbar uses its own wrapper (hev-socks5-tunnel/hev_jni.c) that takes the
# config as a string and lives in com.breakthebarriers.unbar.tunnel.
# (1.0.5-beta48) src/hev-jni.c and src/hev-jni.h were deleted from the
# vendored tree (they held a dead, never-compiled copy of the stats
# patch). The filter-out below is kept as a guard for a future
# re-vendor: compiled in, its JNI_OnLoad would fail FindClass and break
# System.loadLibrary.

MY_LOCAL_PATH := $(call my-dir)
HEV_PATH := $(MY_LOCAL_PATH)/hev-socks5-tunnel-src

# Third-party static libraries (from upstream's submodules).
include $(HEV_PATH)/third-part/yaml/Android.mk
include $(HEV_PATH)/third-part/lwip/Android.mk
ENABLE_MEMALLOC_SLICE := 0
include $(HEV_PATH)/third-part/hev-task-system/Android.mk

# Collect all tunnel-bridge C sources (src/ recursively, including
# src/core/ and src/misc/), excluding upstream's own JNI binding
# should a re-vendor bring it back (1.0.5-beta48).
rwildcard=$(foreach d,$(wildcard $1*), \
          $(call rwildcard,$d/,$2) \
          $(filter $(subst *,%,$2),$d))
HEV_SRC_DIR := $(HEV_PATH)/src
HEV_SRCFILES := $(call rwildcard,$(HEV_SRC_DIR)/,*.c *.S)
HEV_SRCFILES := $(filter-out $(HEV_SRC_DIR)/hev-jni.c,$(HEV_SRCFILES))
HEV_SRCFILES := $(patsubst $(HEV_SRC_DIR)/%,src/%,$(HEV_SRCFILES))
HEV_INCLUDES := \
    $(HEV_PATH)/src \
    $(HEV_PATH)/src/misc \
    $(HEV_PATH)/src/core/include \
    $(HEV_PATH)/third-part/yaml/include \
    $(HEV_PATH)/third-part/lwip/src/include \
    $(HEV_PATH)/third-part/lwip/src/ports/include \
    $(HEV_PATH)/third-part/hev-task-system/include

# tunnel-bridge shared library
# (LOCAL_PATH must be the vendored tree root so the relative
# LOCAL_SRC_FILES paths resolve inside it, not inside whichever
# third-part module was included last.)
LOCAL_PATH := $(HEV_PATH)
include $(CLEAR_VARS)
LOCAL_MODULE := hev-socks5-tunnel
LOCAL_SRC_FILES := $(HEV_SRCFILES)
LOCAL_C_INCLUDES := $(HEV_INCLUDES)
LOCAL_CFLAGS += -DFD_SET_DEFINED -DSOCKLEN_T_DEFINED -DENABLE_LIBRARY
LOCAL_CFLAGS += -fno-stack-clash-protection
# 1.0.13: drop unused sections so the .so is smaller.
LOCAL_CFLAGS += -ffunction-sections -fdata-sections
LOCAL_CFLAGS += -DCOMMIT_ID=\"2.21.0-unbar\"
ifeq ($(TARGET_ARCH_ABI),armeabi-v7a)
LOCAL_CFLAGS += -mfpu=neon
endif
LOCAL_STATIC_LIBRARIES := yaml lwip hev-task-system
LOCAL_LDFLAGS += -Wl,-z,max-page-size=16384
LOCAL_LDFLAGS += -Wl,-z,common-page-size=16384
# 1.0.13: strip symbols and drop unused sections (smaller .so).
LOCAL_LDFLAGS += -Wl,--gc-sections -s
include $(BUILD_SHARED_LIBRARY)

# JNI wrapper (Unbar's own, see hev-socks5-tunnel/hev_jni.c)
LOCAL_PATH := $(MY_LOCAL_PATH)
include $(CLEAR_VARS)

LOCAL_MODULE := hev-tunnel-jni
LOCAL_SRC_FILES := hev-socks5-tunnel/hev_jni.c
LOCAL_C_INCLUDES := $(HEV_PATH)/src
LOCAL_SHARED_LIBRARIES := hev-socks5-tunnel
LOCAL_LDLIBS := -llog
LOCAL_LDFLAGS += -Wl,-z,max-page-size=16384
LOCAL_LDFLAGS += -Wl,-z,common-page-size=16384
LOCAL_LDFLAGS += -Wl,--gc-sections -s

include $(BUILD_SHARED_LIBRARY)
