"""Shared input and reporting rules for first-sale acceptance checks."""

import importlib.util
import json
from pathlib import Path


def load_check(command):
    path = Path(__file__).with_name(f"{command}.py")
    spec = importlib.util.spec_from_file_location(command.replace("-", "_"), path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


preflight = load_check("release-preflight")
ARGS = {"--input", "--candidate", "--target"}
IDENTITY = {"candidateCommit", "targetEnvironment", "orderRef"}


def is_candidate(value):
    return preflight.matches(preflight.SHA, value)


def is_target(value):
    return preflight.is_label(value) and value not in preflight.TECHNICAL_ENVIRONMENTS.values()


def arguments(args, options=ARGS):
    if len(args) % 2:
        raise preflight.InvalidEvidence("INVALID_ARGUMENTS")
    values = {}
    for option, value in zip(args[::2], args[1::2]):
        if option not in options or option in values or not value or value.startswith("--"):
            raise preflight.InvalidEvidence("INVALID_ARGUMENTS")
        values[option] = value
    preflight.validate_present(values, "--candidate", is_candidate)
    preflight.validate_present(values, "--target", is_target)
    return values


def validate_identity_fields(document):
    preflight.validate_present(document, "candidateCommit", is_candidate)
    preflight.validate_present(document, "targetEnvironment", is_target)
    preflight.validate_present(document, "orderRef", lambda value: preflight.matches(preflight.EVIDENCE_ID, value))


def check_identity(document, candidate, target, source_names):
    sources = [document] + [document.get(name, {}) for name in source_names]
    for field, expected, reason in (("candidateCommit", candidate, "CANDIDATE_MISMATCH"),
                                    ("targetEnvironment", target, "ENVIRONMENT_MISMATCH"),
                                    ("orderRef", document.get("orderRef"), "ORDER_REFERENCE_MISMATCH")):
        observed = {source[field] for source in sources if field in source}
        if len(observed) > 1 or (expected is not None and observed - {expected}):
            return "FAIL", reason
    if "schemaVersion" not in document or any(not IDENTITY <= source.keys() for source in sources):
        return "BLOCKED", "IDENTITY_MISSING"
    return "PASS", "IDENTITY_MATCH"


def emit(checks, success="PASS"):
    statuses = {check["status"] for check in checks}
    status, code = next((item for item in (("FAIL", 1), ("BLOCKED", 2)) if item[0] in statuses), (success, 0))
    print(json.dumps({"schemaVersion": 1, "result": status, "exitCode": code, "checks": checks}, separators=(",", ":")))
    return code


def run(args, compare):
    try:
        values = arguments(args)
    except preflight.InvalidEvidence as error:
        return emit([preflight.check_result("INPUT", "FAIL", str(error))])
    if ARGS != values.keys():
        return emit([preflight.check_result("INPUT", "BLOCKED", "ARGUMENTS_MISSING")])
    _, checks = inspect_input("INPUT", values["--input"],
                              lambda document: compare(document, values["--candidate"], values["--target"]))
    return emit(checks)


def inspect_input(check_id, path, evaluate):
    if path is None:
        return {}, [preflight.check_result(check_id, "BLOCKED", "MISSING_INPUT")]
    try:
        document = preflight.read_manifest(path)
        return document, evaluate(document)
    except preflight.InvalidEvidence as error:
        status, reason = "FAIL", str(error)
    except FileNotFoundError:
        status, reason = "BLOCKED", "INPUT_NOT_FOUND"
    except IsADirectoryError:
        status, reason = "FAIL", "NOT_REGULAR_FILE"
    except OSError:
        status, reason = "FAIL", "INPUT_UNREADABLE"
    except (ValueError, RecursionError):
        status, reason = "FAIL", "INVALID_JSON"
    return {}, [preflight.check_result(check_id, status, reason)]
