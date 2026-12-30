#!/system/bin/sh
# Experimental IPv4 hotspot <-> ZeroTier LAN-to-LAN. Runs as root from the module.
#
# Default-off. Only manages the two ZTLAN_* chains and their jumps. Does not
# change global forwarding sysctl or any other application's firewall rules.

SELF=$0
DIR=${SELF%/*}
. "$DIR/lib.sh"

umask 022

log_lan() {
  printf '%s %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "$*" >> "$LAN_LOG" 2>/dev/null
}

remove_rules() {
  # Android's legacy iptables -S can report an absent chain in the wrong
  # table as success. Never probe either chain in both tables: explicitly
  # address only the table/chain pairs this feature owns.
  remove_jumps_pair nat ZTLAN_NAT POSTROUTING || return 1
  remove_jumps_pair filter ZTLAN_FWD FORWARD || return 1
  if ipt -t nat -F ZTLAN_NAT; then
    ipt -t nat -X ZTLAN_NAT || return 1
  fi
  if ipt -t filter -F ZTLAN_FWD; then
    ipt -t filter -X ZTLAN_FWD || return 1
  fi
  ! ipt -t nat -L ZTLAN_NAT -n && ! ipt -t filter -L ZTLAN_FWD -n
}

ipt() {
  iptables -w 2 "$@" >/dev/null 2>&1
}

valid_iface() {
  case "$1" in ""|[!A-Za-z0-9]*|*[!A-Za-z0-9_.-]*) return 1 ;; esac
  [ "${#1}" -le 15 ]
}

valid_target() {
  valid_iface "$1" || return 1
  case "$1" in zt*) return 0 ;; *) return 1 ;; esac
}

valid_hotspot() {
  valid_iface "$1" || return 1
  case "$1" in zt*|lo|dummy*|tun*|wg*|rmnet*|ccmni*) return 1 ;; *) return 0 ;; esac
}

valid_request() {
  case "$1" in ""|*[!A-Za-z0-9_-]*) return 1 ;; esac
  [ "${#1}" -le 40 ]
}

iface_exists() {
  ip link show dev "$1" >/dev/null 2>&1
}

hotspot_cidr() {
  ip -4 addr show dev "$1" 2>/dev/null | awk '/inet / {print $2; exit}'
}

load_config() {
  ENABLED=0
  TARGET=
  HOT=
  if [ -f "$LAN_CONF" ]; then
    while IFS='=' read -r key value; do
      case "$key" in
        enabled) [ "$value" = 1 ] && ENABLED=1 ;;
        target) TARGET=$value ;;
        hotspot) HOT=$value ;;
      esac
    done < "$LAN_CONF"
  fi
}

write_config() {
  tmp="$LAN_CONF.$$"
  printf 'enabled=1\ntarget=%s\nhotspot=%s\n' "$1" "$2" > "$tmp" &&
    chmod 0600 "$tmp" && mv -f "$tmp" "$LAN_CONF"
}

disable_config() {
  rm -f "$LAN_CONF"
}

set_request() {
  printf '%s' "$1" > "$LAN_REQUEST"
  chmod 0600 "$LAN_REQUEST"
}

load_request() {
  REQUEST=
  [ -f "$LAN_REQUEST" ] && REQUEST=$(cat "$LAN_REQUEST")
  valid_request "$REQUEST" || REQUEST=
}

collect_candidates() {
  tmp="$LAN_CANDIDATES.$$"
  {
  ip -o -4 addr show 2>/dev/null | sed 's/\\/ /g' | awk '
    / scope global / {
      iface=$2; sub(/:$/, "", iface); sub(/@.*/, "", iface)
      if ($4 ~ /^[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+\// &&
          iface !~ /^(lo|zt|dummy|tun|wg|rmnet|ccmni)/) print "iface=" iface "|" $4
    }' | sort -u
  ip -o link show 2>/dev/null | awk -F': ' '
    $2 ~ /^zt[A-Za-z0-9_.-]+(@.*)?$/ {
      iface=$2; sub(/@.*/, "", iface); print "target=" iface
    }' | sort -u
  } > "$tmp"
  chmod 0644 "$tmp"
  mv -f "$tmp" "$LAN_CANDIDATES"
}

publish() {
  state=$1
  enabled=$2
  reason=${3:-}
  cidr=${4:-}
  tmp="$LAN_STATUS.$$"
  {
    printf 'version=1\nstate=%s\nenabled=%s\nrequest=%s\ntarget=%s\nhotspot=%s\ncidr=%s\nreason=%s\n' \
      "$state" "$enabled" "$REQUEST" "$TARGET" "$HOT" "$cidr" "$reason"
    [ -f "$LAN_CANDIDATES" ] && cat "$LAN_CANDIDATES"
  } > "$tmp" || return 1
  chmod 0644 "$tmp"
  mv -f "$tmp" "$LAN_STATUS" || return 1
  if [ -d "$APPROOT/run" ]; then
    cp "$LAN_STATUS" "$APPROOT/run/lan-status.$$" &&
      chmod 0644 "$APPROOT/run/lan-status.$$" &&
      mv -f "$APPROOT/run/lan-status.$$" "$APPROOT/run/lan-status"
  fi
}

remove_jumps_pair() {
  table=$1
  chain=$2
  parent=$3
  n=0
  while ipt -t "$table" -C "$parent" -j "$chain"; do
    ipt -t "$table" -D "$parent" -j "$chain" || return 1
    n=$((n + 1))
    [ "$n" -lt 32 ] || return 1
  done
  ! ipt -t "$table" -C "$parent" -j "$chain"
}

ensure_chain() {
  ipt -t "$1" -N "$2" || ipt -t "$1" -L "$2" -n
}

ensure_jump() {
  ipt -t "$1" -C "$2" -j "$3" || ipt -t "$1" -I "$2" 1 -j "$3"
}

add_forward_rule() {
  iface_in=$1
  iface_out=$2
  states=$3
  ipt -A ZTLAN_FWD -i "$iface_in" -o "$iface_out" \
    -m state --state "$states" -j ACCEPT
}

chain_rule_count() {
  iptables -w 2 -t "$1" -S "$2" 2>/dev/null | grep -c '^-A '
}

jump_count() {
  iptables -w 2 -t "$1" -S "$2" 2>/dev/null | grep -c -- "-j $3\$"
}

rules_present() {
  ipt -t nat -C POSTROUTING -j ZTLAN_NAT &&
    ipt -C FORWARD -j ZTLAN_FWD &&
    [ "$(jump_count nat POSTROUTING ZTLAN_NAT)" = 1 ] &&
    [ "$(jump_count filter FORWARD ZTLAN_FWD)" = 1 ] &&
    [ "$(chain_rule_count nat ZTLAN_NAT)" = 1 ] &&
    [ "$(chain_rule_count filter ZTLAN_FWD)" = 2 ] &&
    ipt -t nat -C ZTLAN_NAT -s "$CIDR" -o "$TARGET" -j MASQUERADE &&
    ipt -C ZTLAN_FWD -i "$HOT" -o "$TARGET" \
      -m state --state NEW,ESTABLISHED,RELATED -j ACCEPT &&
    ipt -C ZTLAN_FWD -i "$TARGET" -o "$HOT" \
      -m state --state ESTABLISHED,RELATED -j ACCEPT
}

apply_rules() {
  ensure_chain nat ZTLAN_NAT &&
    ensure_chain filter ZTLAN_FWD &&
    ensure_jump nat POSTROUTING ZTLAN_NAT &&
    ensure_jump filter FORWARD ZTLAN_FWD &&
    ipt -t nat -A ZTLAN_NAT -s "$CIDR" -o "$TARGET" -j MASQUERADE &&
    add_forward_rule "$HOT" "$TARGET" NEW,ESTABLISHED,RELATED &&
    add_forward_rule "$TARGET" "$HOT" ESTABLISHED,RELATED
}

wait_state() {
  if remove_rules; then
    publish waiting 1 "$1"
    log_lan "waiting: $1"
    return 0
  fi
  # Keep the selected config so a later init/monitor can retry cleanup.
  # The app offers an explicit off button for an error state.
  publish error 1 cleanup_failed
  log_lan "cleanup failed while waiting: $1"
  return 1
}

reconcile_once() {
  load_config
  load_request
  collect_candidates
  if [ "$ENABLED" != 1 ]; then
    if remove_rules; then publish disabled 0; return 0; fi
    publish error 0 cleanup_failed
    return 1
  fi
  if ! valid_target "$TARGET" || ! valid_hotspot "$HOT"; then
    disable_config
    if ! remove_rules; then publish error 0 cleanup_failed; return 1; fi
    publish error 0 invalid_config
    return 1
  fi
  if ! iface_exists "$TARGET"; then
    wait_state target_unavailable
    return $?
  fi
  if ! iface_exists "$HOT"; then
    wait_state hotspot_unavailable
    return $?
  fi
  CIDR=$(hotspot_cidr "$HOT")
  if [ -z "$CIDR" ]; then
    wait_state hotspot_no_ipv4
    return $?
  fi
  # Explicitly turning the feature off works even with forwarding disabled.
  # Only readiness for a new enabled state depends on the system setting.
  if [ "$(cat /proc/sys/net/ipv4/ip_forward 2>/dev/null)" != 1 ]; then
    wait_state forwarding_off
    return $?
  fi
  if rules_present; then
    publish enabled 1 "" "$CIDR"
    return 0
  fi
  if ! remove_rules || ! apply_rules; then
    if ! remove_rules; then
      publish error 1 cleanup_failed
      log_lan "rule application and cleanup failed"
      return 1
    fi
    disable_config
    publish error 0 rule_apply_failed
    log_lan "firewall rule application failed; feature disabled"
    return 1
  fi
  if ! rules_present; then
    if ! remove_rules; then
      publish error 1 cleanup_failed
      return 1
    fi
    disable_config
    publish error 0 rule_apply_failed
    return 1
  fi
  publish enabled 1 "" "$CIDR"
  log_lan "active: $HOT ($CIDR) <-> $TARGET"
}

init_locked() {
  rm -f "$LAN_REQUEST"
  load_config
  collect_candidates
  if [ "$ENABLED" = 1 ]; then
    reconcile_once
    return $?
  fi
  if remove_rules; then publish disabled 0; return 0; fi
  publish error 0 cleanup_failed
  return 1
}

on_locked() {
  req=$1
  zt=$2
  hot=$3
  valid_request "$req" || return 2
  set_request "$req"
  load_request
  load_config
  collect_candidates
  if [ "$zt" = "$hot" ] || ! valid_target "$zt" || ! iface_exists "$zt"; then
    if [ "$ENABLED" = 1 ]; then
      # Don't leave the old destination's firewall rules active after a
      # rejected update. Keep the explicit opt-in and wait for a retry.
      wait_state invalid_target
      return 1
    fi
    disable_config
    if ! remove_rules; then publish error 0 cleanup_failed; return 1; fi
    publish error 0 invalid_target
    return 1
  fi
  if ! valid_hotspot "$hot" || ! iface_exists "$hot"; then
    if [ "$ENABLED" = 1 ]; then
      wait_state invalid_hotspot
      return 1
    fi
    disable_config
    if ! remove_rules; then publish error 0 cleanup_failed; return 1; fi
    publish error 0 invalid_hotspot
    return 1
  fi
  write_config "$zt" "$hot" || { publish error 0 rule_apply_failed; return 1; }
  reconcile_once
}

off_locked() {
  req=$1
  valid_request "$req" && set_request "$req"
  load_request
  load_config
  # Stop the monitor before this cleanup. Keep config on failure so the next
  # init/monitor can retry teardown instead of silently losing the state.
  if remove_rules; then
    disable_config
    publish disabled 0
    log_lan "disabled"
    return 0
  fi
  publish error 1 cleanup_failed
  log_lan "disable cleanup failed"
  return 1
}

run_locked() {
  # Android toybox flock supports only `[-sxun] fd`, without -w or a command.
  # Keep the descriptor open across the child and retry bounded attempts.
  (
    tries=0
    until flock -n 9; do
      tries=$((tries + 1))
      [ "$tries" -lt 8 ] || exit 75
      sleep 1
    done
    "$@"
  ) 9>"$LAN_LOCKFILE"
}

stop_monitor() {
  [ -f "$LAN_MONITOR_PID" ] || return 0
  pid=$(cat "$LAN_MONITOR_PID" 2>/dev/null)
  case "$pid" in ""|*[!0-9]*) rm -f "$LAN_MONITOR_PID"; return 0 ;; esac
  if [ -r "/proc/$pid/cmdline" ]; then
    cmd=$(tr '\0' ' ' < "/proc/$pid/cmdline")
    case "$cmd" in
      *"$SELF"*monitor*|*"lan.sh"*monitor*) kill "$pid" 2>/dev/null ;;
    esac
  fi
  rm -f "$LAN_MONITOR_PID"
}

start_monitor() {
  stop_monitor
  nohup "$SELF" monitor </dev/null >> "$LAN_LOG" 2>&1 &
  printf '%s\n' "$!" > "$LAN_MONITOR_PID"
}

monitor_loop() {
  while :; do
    load_config
    [ "$ENABLED" = 1 ] || exit 0
    run_locked reconcile_once
    rc=$?
    [ "$rc" = 1 ] && exit 0
    [ "$rc" = 75 ] || sleep 3
  done
}

case "$1" in
  init)
    stop_monitor
    run_locked init_locked
    rc=$?
    load_config
    [ "$ENABLED" = 1 ] && start_monitor
    exit "$rc" ;;
  on)
    [ "$#" = 4 ] || { echo "usage: lan.sh on REQUEST ZT_IFACE HOTSPOT_IFACE" >&2; exit 2; }
    run_locked on_locked "$2" "$3" "$4"
    rc=$?
    load_config
    [ "$ENABLED" = 1 ] && start_monitor
    exit "$rc" ;;
  off)
    stop_monitor
    run_locked off_locked "${2:-}"
    exit $? ;;
  teardown)
    stop_monitor
    run_locked off_locked ""
    rm -f "$LAN_REQUEST" "$LAN_CANDIDATES"
    exit $? ;;
  monitor)
    monitor_loop ;;
  *)
    echo "usage: lan.sh {init|on|off|teardown|monitor}" >&2
    exit 2 ;;
esac
