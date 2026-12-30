# variables

ZTROOT=/data/adb/zerotier
APPROOT=/data/data/com.eventlowop.zerotier_magisk_app/app_flutter

ZT_LOG=$ZTROOT/run/zerotier.log
DAEMON_LOG=$ZTROOT/run/daemon.log

PIPE_CLI=$ZTROOT/run/pipe
PIPE_APP=$APPROOT/run/pipe

# Opt-in LAN-to-LAN feature. The configuration is root-owned and default-off.
LAN_CONF=$ZTROOT/lan.conf
LAN_STATUS=$ZTROOT/run/lan-status
LAN_REQUEST=$ZTROOT/run/lan-request
LAN_LOCKFILE=$ZTROOT/run/lan.lock
LAN_MONITOR_PID=$ZTROOT/run/lan-monitor.pid
LAN_CANDIDATES=$ZTROOT/run/lan-candidates
LAN_LOG=$ZTROOT/run/lan.log

# LD_LIBRARY_PATH for NDK
export LD_LIBRARY_PATH=/system/lib64:/data/adb/zerotier/lib

__start() {
  # add main route table to lookup rules
  ip rule add from all lookup main priority 1
  ip -6 rule add from all lookup main priority 1

  # start zerotier daemon
  nohup $ZTROOT/zerotier-one -d >> $ZT_LOG 2>&1 &
}
