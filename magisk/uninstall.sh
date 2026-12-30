#!/system/bin/sh

MODDIR=${0%/*}

# Remove only the firewall state owned by this module before deleting its files.
# Don't erase the recovery copy/status if we cannot confirm the firewall
# teardown. A failed cleanup must remain actionable, not become orphan rules.
if [ -x /data/adb/zerotier/lan.sh ]; then
  /data/adb/zerotier/lan.sh teardown >/dev/null 2>&1 || exit 1
fi
rm -rf /data/adb/zerotier
