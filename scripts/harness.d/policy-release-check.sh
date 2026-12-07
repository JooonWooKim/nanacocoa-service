#!/bin/sh

set -eu
. "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)/lib.sh"

invalid_arguments() {
	printf '%s\n' '{"schemaVersion":1,"result":"FAIL","exitCode":1,"checks":[{"id":"INPUT","status":"FAIL","reason":"INVALID_ARGUMENTS"}]}'
	exit 1
}

absolute_path() {
	case "$1" in
		/*) printf '%s\n' "$1" ;;
		*) printf '%s/%s\n' "$(pwd -P)" "$1" ;;
	esac
}

unset NC_POLICY_CHECK_CATALOG NC_POLICY_CHECK_APPROVAL NC_POLICY_CHECK_FEE
while [ "$#" -gt 0 ]; do
	[ "$#" -ge 2 ] || invalid_arguments
	case "$2" in ''|--*) invalid_arguments ;; esac
	case "$1" in
		--catalog) [ -z "${NC_POLICY_CHECK_CATALOG+x}" ] || invalid_arguments
			NC_POLICY_CHECK_CATALOG=$(absolute_path "$2")
			export NC_POLICY_CHECK_CATALOG ;;
		--approval) [ -z "${NC_POLICY_CHECK_APPROVAL+x}" ] || invalid_arguments
			NC_POLICY_CHECK_APPROVAL=$(absolute_path "$2")
			export NC_POLICY_CHECK_APPROVAL ;;
		--checkout-fee-won) [ -z "${NC_POLICY_CHECK_FEE+x}" ] || invalid_arguments
			export NC_POLICY_CHECK_FEE="$2" ;;
		*) invalid_arguments ;;
	esac
	shift 2
done

cd "$PROJECT_DIR"
if report=$(./gradlew --quiet --console=plain policyReleaseCheck 2>/dev/null); then
	report=$(printf '%s\n' "$report" | grep -Ex '\{"schemaVersion":1,"result":"(PASS|FAIL|BLOCKED)","exitCode":[012],"checks":\[(\{"id":"[A-Z_]+","status":"(PASS|FAIL|BLOCKED)","reason":"[A-Z_]+"\},?)*\]\}' || true)
	case "$report" in
		*'"result":"PASS","exitCode":0,'*) printf '%s\n' "$report"; exit 0 ;;
		*'"result":"FAIL","exitCode":1,'*) printf '%s\n' "$report"; exit 1 ;;
		*'"result":"BLOCKED","exitCode":2,'*) printf '%s\n' "$report"; exit 2 ;;
	esac
fi
printf '%s\n' '{"schemaVersion":1,"result":"BLOCKED","exitCode":2,"checks":[{"id":"INPUT","status":"BLOCKED","reason":"CHECK_UNAVAILABLE"}]}'
exit 2
