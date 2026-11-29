"""Test the policy used by smoke against resolved Compose models."""

import importlib.util
from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[3]
spec = importlib.util.spec_from_file_location("mysql_compose_policy", ROOT / "scripts/harness.d/mysql-compose-policy.py")
policy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(policy)


def model(debug=False):
    mysql = {
        "networks": {"backend": {}},
        "volumes": [{"type": "volume", "source": "mysql-data", "target": "/var/lib/mysql"}],
    }
    config = {"services": {"mysql": mysql}, "networks": {"backend": {"internal": True}},
              "volumes": {"mysql-data": {}}}
    if debug:
        mysql["networks"]["database-client"] = {}
        config["networks"]["database-client"] = {}
        mysql["ports"] = [{"host_ip": "127.0.0.1", "published": policy.DEBUG_PORT,
                           "target": 3306, "protocol": "tcp"}]
    return config


class MySqlComposePolicyTest(unittest.TestCase):
    def test_valid_models_and_opt_in_boundary(self):
        self.assertTrue(policy.valid_mysql_access(model(), debug=False))
        self.assertTrue(policy.valid_mysql_access(model(debug=True), debug=True))
        self.assertFalse(policy.valid_mysql_access(model(debug=True), debug=False))
        self.assertFalse(policy.valid_mysql_access(model(), debug=True))

    def test_default_rejects_loopback_binding_or_host_network(self):
        config = model()
        mysql = config["services"]["mysql"]
        mysql["ports"] = model(debug=True)["services"]["mysql"]["ports"]
        self.assertFalse(policy.valid_mysql_access(config, debug=False))
        mysql["ports"] = []
        mysql["network_mode"] = "host"
        self.assertFalse(policy.valid_mysql_access(config, debug=False))

    def test_debug_rejects_public_bindings_and_other_ports(self):
        for field, value in (("host_ip", "0.0.0.0"), ("published", "3306"), ("target", 3307), ("protocol", "udp")):
            with self.subTest(field=field):
                config = model(debug=True)
                config["services"]["mysql"]["ports"][0][field] = value
                self.assertFalse(policy.valid_mysql_access(config, debug=True))

    def test_rejects_nonisolated_backend_and_changed_data_mount(self):
        for debug in (False, True):
            with self.subTest(debug=debug):
                config = model(debug)
                config["networks"]["backend"]["internal"] = False
                self.assertFalse(policy.valid_mysql_access(config, debug))
                config["networks"]["backend"]["internal"] = True
                config["volumes"]["mysql-data"]["external"] = True
                self.assertFalse(policy.valid_mysql_access(config, debug))
                config["volumes"]["mysql-data"]["external"] = False
                config["services"]["mysql"]["volumes"][0]["source"] = "replaced"
                self.assertFalse(policy.valid_mysql_access(config, debug))


if __name__ == "__main__":
    unittest.main()
