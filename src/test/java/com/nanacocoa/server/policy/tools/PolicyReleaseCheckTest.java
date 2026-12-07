package com.nanacocoa.server.policy.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.nanacocoa.server.policy.tools.PolicyReleaseCheck.Status.BLOCKED;
import static com.nanacocoa.server.policy.tools.PolicyReleaseCheck.Status.FAIL;
import static com.nanacocoa.server.policy.tools.PolicyReleaseCheck.Status.PASS;
import static org.assertj.core.api.Assertions.assertThat;

class PolicyReleaseCheckTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PRIVATE_TEXT = "private-synthetic-marker";
    @TempDir Path temp;
    private Path catalog;
    private Path approval;
    private ObjectNode candidate;

    @BeforeEach
    void prepareCatalog() throws IOException {
        catalog = temp.resolve("candidate " + PRIVATE_TEXT + ".json");
        approval = temp.resolve("approval.json");
        try (var input = getClass().getResourceAsStream("/policies/approved-test-catalog.json")) {
            candidate = (ObjectNode) JSON.readTree(input);
        }
        for (var document : candidate.path("documents")) {
            ((ObjectNode) document).put("approvedBy", PRIVATE_TEXT).put("body", PRIVATE_TEXT);
        }
        write(catalog, candidate);
    }

    @Test
    void approvesFixedShippingFeeIncludingExplicitZero() throws Exception {
        for (int fee : new int[] {3_000, 0}) {
            write(approval, approval(fee));
            var report = evaluate(Integer.toString(fee));
            assertThat(report.result()).isEqualTo(PASS);
            assertThat(report.exitCode()).isZero();
            assertThat(report.checks()).extracting(PolicyReleaseCheck.Check::status).containsOnly(PASS);
        }
    }

    @Test
    void blocksMissingInputsEvidenceAndEmptyPublishedCatalog() throws Exception {
        assertThat(PolicyReleaseCheck.evaluate(null, null, null).checks())
                .extracting(PolicyReleaseCheck.Check::reason)
                .containsExactly("CATALOG_MISSING", "APPROVAL_MISSING", "EFFECTIVE_FEE_MISSING");
        var summary = approval(0);
        summary.remove("evidenceId");
        write(approval, summary);
        assertReason(evaluate("0"), BLOCKED, "EVIDENCE_ID_MISSING");
        write(catalog, JSON.createObjectNode().put("revision", 0).set("documents", JSON.createArrayNode()));
        assertReason(evaluate("0"), BLOCKED, "NO_PUBLISHED_POLICIES");
    }

    @Test
    void rejectsInvalidCatalogsUsingRuntimeRules() throws Exception {
        write(approval, approval(0));
        var duplicate = candidate.deepCopy();
        duplicate.withArray("documents").set(1, duplicate.path("documents").get(0));
        var future = candidate.deepCopy();
        ((ObjectNode) future.path("documents").get(0)).put("effectiveAt", "2199-01-01T00:00:00Z");
        for (var invalid : new ObjectNode[] {duplicate, future}) {
            write(catalog, invalid);
            assertReason(evaluate("0"), FAIL, "CATALOG_INVALID");
        }
    }

    @Test
    void rejectsChangedVersionConsentAndSameVersionBodyEdits() throws Exception {
        var approved = approval(0);
        var differentVersion = approved.deepCopy();
        ((ObjectNode) differentVersion.path("documents").get(0)).put("version", "different");
        write(approval, differentVersion);
        assertReason(evaluate("0"), FAIL, "POLICY_METADATA_MISMATCH");
        var differentMode = approved.deepCopy();
        ((ObjectNode) differentMode.path("documents").get(0)).put("consentMode", "OPTIONAL_EMAIL");
        write(approval, differentMode);
        assertReason(evaluate("0"), FAIL, "POLICY_METADATA_MISMATCH");
        write(approval, approved);
        ((ObjectNode) candidate.path("documents").get(0)).put("body", PRIVATE_TEXT + " changed");
        write(catalog, candidate);
        assertReason(evaluate("0"), FAIL, "CATALOG_HASH_MISMATCH");
    }

    @Test
    void rejectsInvalidFeesAndDistinguishesMissingApprovalFee() throws Exception {
        var summary = approval(3_000);
        write(approval, summary);
        assertReason(evaluate("0"), FAIL, "FEE_MISMATCH");
        for (String invalid : new String[] {"-1", "1.5", "9007199254740992", PRIVATE_TEXT}) {
            assertReason(evaluate(invalid), FAIL, "EFFECTIVE_FEE_INVALID");
        }
        summary.remove("shippingFeeWon");
        write(approval, summary);
        assertReason(evaluate("0"), BLOCKED, "APPROVED_FEE_MISSING");
        summary.put("shippingFeeWon", -1);
        write(approval, summary);
        assertReason(evaluate("0"), FAIL, "APPROVAL_INVALID");
    }

    @Test
    void doesNotEchoInputValuesInReports() throws Exception {
        write(approval, approval(0));
        assertThat(JSON.writeValueAsString(evaluate("0"))).doesNotContain(PRIVATE_TEXT, catalog.toString());
        Files.writeString(approval, "{\"evidenceId\":\"" + PRIVATE_TEXT + "\",\"evidenceId\":null}");
        var result = evaluate("0");
        assertReason(result, FAIL, "APPROVAL_INVALID");
        assertThat(JSON.writeValueAsString(result)).doesNotContain(PRIVATE_TEXT, approval.toString());
    }

    private ObjectNode approval(long fee) throws Exception {
        var summary = JSON.createObjectNode().put("revision", candidate.path("revision").asLong())
                .put("shippingFeeWon", fee).put("evidenceId", "ev-0123456789abcdef")
                .put("catalogSha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(catalog))));
        var documents = summary.putArray("documents");
        for (var document : candidate.path("documents")) {
            documents.addObject().setAll(((ObjectNode) document).deepCopy().retain("documentCode", "version", "consentMode"));
        }
        return summary;
    }

    private PolicyReleaseCheck.Report evaluate(String fee) {
        return PolicyReleaseCheck.evaluate(catalog.toString(), approval.toString(), fee);
    }

    private void assertReason(PolicyReleaseCheck.Report report, PolicyReleaseCheck.Status status, String reason) {
        assertThat(report.result()).isEqualTo(status);
        assertThat(report.checks()).extracting(PolicyReleaseCheck.Check::reason).contains(reason);
    }

    private void write(Path path, ObjectNode node) throws IOException {
        Files.write(path, JSON.writeValueAsBytes(node));
    }
}
