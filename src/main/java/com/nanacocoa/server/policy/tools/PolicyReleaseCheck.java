package com.nanacocoa.server.policy.tools;

import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.nanacocoa.server.common.exception.NanacocoaException;
import com.nanacocoa.server.order.config.CheckoutShippingProperties;
import com.nanacocoa.server.policy.entity.ConsentMode;
import com.nanacocoa.server.policy.service.PolicyCatalog;
import com.nanacocoa.server.policy.service.PolicyFileStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/** Offline comparison. The JSON report contains only fixed labels and reason codes. */
public final class PolicyReleaseCheck {
    private static final ObjectMapper JSON = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES,
                    DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .build();
    private static final int MAX_CATALOG_BYTES = 16 * 1024 * 1024;
    private static final int MAX_APPROVAL_BYTES = 64 * 1024;

    private PolicyReleaseCheck() {}

    public static void main(String[] args) throws IOException {
        var report = evaluate(System.getenv("NC_POLICY_CHECK_CATALOG"), System.getenv("NC_POLICY_CHECK_APPROVAL"),
                System.getenv("NC_POLICY_CHECK_FEE"));
        System.out.println(JSON.writeValueAsString(report));
    }

    static Report evaluate(String catalogPath, String approvalPath, String fee) {
        var checks = new ArrayList<Check>();
        Candidate candidate = readCatalog(catalogPath, checks);
        Approval approval = readApproval(approvalPath, candidate, checks);
        checks.add(checkShippingFee(fee, approval));
        Status result = Status.PASS;
        for (var check : checks) {
            if (check.status() == Status.FAIL) {
                result = Status.FAIL;
                break;
            }
            if (check.status() == Status.BLOCKED) result = Status.BLOCKED;
        }
        return new Report(1, result, result.exitCode, List.copyOf(checks));
    }

    private static Candidate readCatalog(String path, List<Check> checks) {
        try {
            byte[] bytes = readFile(path, MAX_CATALOG_BYTES);
            var node = JSON.readTree(bytes);
            if (node == null || !node.hasNonNull("revision")) throw new IOException();
            var catalog = JSON.treeToValue(node, PolicyCatalog.class);
            var store = new PolicyFileStore(JSON);
            store.initialize(catalog);
            var snapshot = store.snapshot();
            if (snapshot.current().isEmpty()) {
                checks.add(new Check("CATALOG", Status.BLOCKED, "NO_PUBLISHED_POLICIES"));
                return null;
            }
            var documents = new HashMap<String, ApprovedDocument>();
            for (var doc : snapshot.current()) {
                documents.put(doc.documentCode(), new ApprovedDocument(doc.documentCode(), doc.version(), doc.consentMode()));
            }
            checks.add(new Check("CATALOG", Status.PASS, "PUBLISHED_POLICIES_VALID"));
            return new Candidate(snapshot.revision(), documents, sha256(bytes));
        } catch (NoSuchFileException missing) {
            checks.add(new Check("CATALOG", Status.BLOCKED, "CATALOG_MISSING"));
        } catch (IOException | IllegalArgumentException | NanacocoaException invalid) {
            checks.add(new Check("CATALOG", Status.FAIL, "CATALOG_INVALID"));
        }
        return null;
    }

    private static Approval readApproval(String path, Candidate candidate, List<Check> checks) {
        try {
            var approval = JSON.readValue(readFile(path, MAX_APPROVAL_BYTES), Approval.class);
            if (approval == null) throw new IOException();
            var documents = approvalDocuments(approval);
            checks.add(compareApproval(approval, candidate, documents));
            return approval;
        } catch (NoSuchFileException missing) {
            checks.add(new Check("APPROVAL", Status.BLOCKED, "APPROVAL_MISSING"));
        } catch (IOException | IllegalArgumentException invalid) {
            checks.add(new Check("APPROVAL", Status.FAIL, "APPROVAL_INVALID"));
        }
        return null;
    }

    private static Map<String, ApprovedDocument> approvalDocuments(Approval approval) throws IOException {
        if (approval.revision() <= 0 || approval.documents() == null || approval.documents().size() != 5
                || approval.catalogSha256() == null || !approval.catalogSha256().matches("[0-9a-f]{64}")
                || (approval.evidenceId() != null && !approval.evidenceId().matches("ev-[0-9a-f]{16,64}"))
                || (approval.shippingFeeWon() != null && !CheckoutShippingProperties.isValidFlatFee(approval.shippingFeeWon()))) {
            throw new IOException();
        }
        var documents = new HashMap<String, ApprovedDocument>();
        for (var doc : approval.documents()) {
            if (doc == null || doc.documentCode() == null || !doc.documentCode().matches("TERMS|PRIVACY|SELLER_INFO|SHIPPING_RETURN|EMAIL_RECEIVE")
                    || doc.version() == null || !doc.version().matches("[A-Za-z0-9._-]{1,64}") || doc.consentMode() == null
                    || documents.putIfAbsent(doc.documentCode(), doc) != null) throw new IOException();
        }
        return documents;
    }

    private static Check compareApproval(Approval approval, Candidate candidate, Map<String, ApprovedDocument> documents) {
        if (candidate == null) return new Check("APPROVAL", Status.BLOCKED, "CATALOG_UNAVAILABLE");
        if (approval.revision() != candidate.revision() || !documents.equals(candidate.documents())) {
            return new Check("APPROVAL", Status.FAIL, "POLICY_METADATA_MISMATCH");
        }
        if (!approval.catalogSha256().equals(candidate.sha256())) {
            return new Check("APPROVAL", Status.FAIL, "CATALOG_HASH_MISMATCH");
        }
        if (approval.evidenceId() == null) return new Check("APPROVAL", Status.BLOCKED, "EVIDENCE_ID_MISSING");
        return new Check("APPROVAL", Status.PASS, "APPROVAL_MATCH");
    }

    private static Check checkShippingFee(String value, Approval approval) {
        if (value == null) return new Check("SHIPPING_FEE", Status.BLOCKED, "EFFECTIVE_FEE_MISSING");
        long amount = value.matches("[0-9]{1,16}") ? Long.parseLong(value) : -1;
        if (!CheckoutShippingProperties.isValidFlatFee(amount)) {
            return new Check("SHIPPING_FEE", Status.FAIL, "EFFECTIVE_FEE_INVALID");
        }
        if (approval == null || approval.shippingFeeWon() == null) {
            return new Check("SHIPPING_FEE", Status.BLOCKED, "APPROVED_FEE_MISSING");
        }
        if (amount != approval.shippingFeeWon()) return new Check("SHIPPING_FEE", Status.FAIL, "FEE_MISMATCH");
        return new Check("SHIPPING_FEE", Status.PASS, "FEE_MATCH");
    }

    private static byte[] readFile(String value, int limit) throws IOException {
        if (value == null) throw new NoSuchFileException("");
        Path path = Path.of(value);
        var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attributes.isRegularFile() || attributes.size() > limit) throw new IOException();
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = input.readNBytes(limit + 1);
            if (bytes.length > limit) throw new IOException();
            return bytes;
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("SHA-256 unavailable", unavailable);
        }
    }

    enum Status {
        PASS(0), FAIL(1), BLOCKED(2);

        private final int exitCode;

        Status(int exitCode) { this.exitCode = exitCode; }
    }
    record Check(String id, Status status, String reason) {}
    record Report(int schemaVersion, Status result, int exitCode, List<Check> checks) {}
    private record Candidate(long revision, Map<String, ApprovedDocument> documents, String sha256) {}
    private record Approval(long revision, List<ApprovedDocument> documents, String catalogSha256, Long shippingFeeWon,
                            String evidenceId) {}
    private record ApprovedDocument(String documentCode, String version, ConsentMode consentMode) {}
}
