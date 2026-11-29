"""Validate the MySQL access contract in resolved Compose models."""

import json
import sys


DEBUG_PORT = "23306"


def valid_mysql_access(config, debug):
    mysql = config["services"]["mysql"]
    networks = config["networks"]
    if (mysql.get("network_mode")
            or set(mysql["networks"]) != ({"backend", "database-client"} if debug else {"backend"})
            or networks["backend"].get("internal") is not True
            or any(networks[name].get("external") for name in mysql["networks"])):
        return False

    (data_mount,) = mysql["volumes"]
    if (data_mount["type"], data_mount["source"], data_mount["target"]) != (
        "volume", "mysql-data", "/var/lib/mysql"
    ) or config["volumes"]["mysql-data"].get("external"):
        return False

    ports = mysql.get("ports", [])
    if not debug:
        return ports == [] and "database-client" not in networks
    (port,) = ports
    return (port["host_ip"], str(port["published"]), port["target"], port.get("protocol", "tcp")) == (
        "127.0.0.1", DEBUG_PORT, 3306, "tcp"
    )


def main(args):
    try:
        if args in (["default"], ["debug"]) and valid_mysql_access(json.load(sys.stdin), args == ["debug"]):
            return 0
    except (ValueError, KeyError, TypeError, AttributeError):
        pass
    print("MySQL Compose 기본·디버그 접근 계약 불일치", file=sys.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
