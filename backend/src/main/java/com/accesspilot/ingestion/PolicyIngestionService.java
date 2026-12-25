package com.accesspilot.ingestion;

import com.accesspilot.audit.AuditService;
import com.accesspilot.common.AppProperties;
import com.accesspilot.copilot.EmbeddingUtils;
import com.accesspilot.copilot.PromptInjectionGuard;
import com.accesspilot.policy.PolicyChunk;
import com.accesspilot.policy.PolicyChunkRepository;
import com.accesspilot.policy.PolicyDocument;
import com.accesspilot.policy.PolicyDocumentRepository;
import com.accesspilot.policy.PolicyStatus;
import com.accesspilot.retrieval.HybridRetrievalService;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

@Service
public class PolicyIngestionService {
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "txt", "md");

    private final PolicyDocumentRepository documentRepository;
    private final PolicyChunkRepository chunkRepository;
    private final PromptInjectionGuard injectionGuard;
    private final AuditService auditService;
    private final HybridRetrievalService retrievalService;
    private final AppProperties properties;

    public PolicyIngestionService(PolicyDocumentRepository documentRepository,
                                  PolicyChunkRepository chunkRepository,
                                  PromptInjectionGuard injectionGuard,
                                  AuditService auditService,
                                  HybridRetrievalService retrievalService,
                                  AppProperties properties) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.injectionGuard = injectionGuard;
        this.auditService = auditService;
        this.retrievalService = retrievalService;
        this.properties = properties;
    }

    @Transactional
    public PolicyDocument ingestFile(UUID tenantId, UUID actorId, String actorEmail,
                                     String title, String category, String versionLabel,
                                     String applicationCode, MultipartFile file) {
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "policy.txt";
        String ext = extensionOf(fileName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("Unsupported file type ." + ext + ". Allowed types: PDF, TXT, MD.");
        }
        if (file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded policy file is empty.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("Unable to read uploaded file.");
        }
        List<PageText> pages = "pdf".equals(ext) ? extractPdfPages(bytes) : List.of(new PageText(1, new String(bytes, StandardCharsets.UTF_8)));
        return ingestPages(tenantId, actorId, actorEmail, title, category, versionLabel, applicationCode, fileName, bytes, pages);
    }

    @Transactional
    public PolicyDocument ingestText(UUID tenantId, UUID actorId, String actorEmail,
                                     String title, String category, String versionLabel,
                                     String applicationCode, String fileName, String rawText) {
        byte[] bytes = rawText.getBytes(StandardCharsets.UTF_8);
        return ingestPages(tenantId, actorId, actorEmail, title, category, versionLabel,
                applicationCode, fileName, bytes, List.of(new PageText(1, rawText)));
    }

    private PolicyDocument ingestPages(UUID tenantId, UUID actorId, String actorEmail,
                                       String title, String category, String versionLabel,
                                       String applicationCode, String fileName, byte[] rawBytes, List<PageText> pages) {
        String checksum = sha256(rawBytes);
        PolicyDocument doc = new PolicyDocument(
                UUID.randomUUID(), tenantId, title, category, versionLabel, applicationCode, fileName, checksum, actorId
        );
        documentRepository.save(doc);

        try {
            int chunkSize = Math.max(300, properties.getAi().getChunkSizeChars());
            int overlap = Math.min(chunkSize / 3, Math.max(0, properties.getAi().getChunkOverlapChars()));
            List<PolicyChunk> chunks = new ArrayList<>();
            int idx = 0;
            int flagged = 0;
            for (PageText page : pages) {
                String currentSection = "General Policy";
                List<String> segments = splitWithOverlap(page.text(), chunkSize, overlap);
                for (String seg : segments) {
                    String trimmed = seg.trim();
                    if (trimmed.length() < 20) continue;
                    String detectedHeading = detectHeading(trimmed);
                    if (detectedHeading != null) currentSection = detectedHeading;
                    PromptInjectionGuard.ScanResult scan = injectionGuard.scan(trimmed);
                    if (scan.flagged()) flagged++;
                    double[] embedding = EmbeddingUtils.embed(title + " " + category + " " + currentSection + " " + trimmed);
                    chunks.add(new PolicyChunk(
                            UUID.randomUUID(),
                            tenantId,
                            doc.getId(),
                            idx++,
                            page.pageNumber(),
                            currentSection,
                            doc.getApplicationCode(),
                            trimmed,
                            EmbeddingUtils.toJson(embedding),
                            scan.flagged()
                    ));
                }
            }
            if (chunks.isEmpty()) {
                doc.setStatus(PolicyStatus.FAILED);
                doc.setErrorMessage("No extractable text found in document.");
                documentRepository.save(doc);
                return doc;
            }
            chunkRepository.saveAll(chunks);
            doc.setChunkCount(chunks.size());
            doc.setFlaggedChunks(flagged);
            doc.setStatus(PolicyStatus.ACTIVE);
            documentRepository.save(doc);
            retrievalService.evictTenant(tenantId);

            auditService.log(tenantId, actorId, actorEmail, "POLICY_INGESTED", "POLICY_DOCUMENT",
                    doc.getId().toString(),
                    String.format("{\"title\":\"%s\",\"version\":\"%s\",\"chunks\":%d,\"flaggedChunks\":%d}",
                            escape(title), escape(versionLabel), chunks.size(), flagged));
            return doc;
        } catch (Exception e) {
            doc.setStatus(PolicyStatus.FAILED);
            doc.setErrorMessage("Ingestion failed: " + e.getMessage());
            documentRepository.save(doc);
            throw e;
        }
    }

    private List<PageText> extractPdfPages(byte[] bytes) {
        List<PageText> pages = new ArrayList<>();
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            int total = pdf.getNumberOfPages();
            for (int p = 1; p <= total; p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                pages.add(new PageText(p, stripper.getText(pdf)));
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to extract text from PDF. Ensure it is not encrypted or corrupted.");
        }
        return pages;
    }

    private List<String> splitWithOverlap(String text, int chunkSize, int overlap) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) return result;
        String normalized = text.replace("\r\n", "\n");
        String[] paragraphs = normalized.split("\n{2,}");
        StringBuilder current = new StringBuilder();
        for (String para : paragraphs) {
            String p = para.trim();
            if (p.isEmpty()) continue;
            if (current.length() + p.length() + 2 <= chunkSize) {
                if (current.length() > 0) current.append("\n\n");
                current.append(p);
            } else {
                if (current.length() > 0) {
                    result.add(current.toString());
                    String tail = overlap > 0 && current.length() > overlap
                            ? current.substring(current.length() - overlap)
                            : "";
                    current = new StringBuilder(tail);
                    if (current.length() > 0) current.append("\n");
                }
                if (p.length() <= chunkSize) {
                    current.append(p);
                } else {
                    int pos = 0;
                    while (pos < p.length()) {
                        int end = Math.min(p.length(), pos + chunkSize);
                        result.add(p.substring(pos, end));
                        pos = end - Math.min(overlap, end - pos);
                        if (end == p.length()) break;
                    }
                    current = new StringBuilder();
                }
            }
        }
        if (current.length() > 0) result.add(current.toString());
        return result;
    }

    private String detectHeading(String text) {
        String firstLine = text.split("\n")[0].trim();
        if (firstLine.startsWith("#")) {
            return firstLine.replaceAll("^#+\\s*", "").trim();
        }
        if (firstLine.length() <= 80 && firstLine.matches("^\\d+(\\.\\d+)*\\s+[A-Z].*")) {
            return firstLine;
        }
        return null;
    }

    private String extensionOf(String fileName) {
        int idx = fileName.lastIndexOf('.');
        return idx >= 0 ? fileName.substring(idx + 1).toLowerCase(Locale.ROOT) : "";
    }

    private String sha256(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            return HexFormat.of().formatHex(digest).substring(0, 16);
        } catch (Exception e) {
            return "unknown";
        }
    }

    private String escape(String s) {
        return s == null ? "" : s.replace("\"", "'").replace("\\", "");
    }

    private record PageText(int pageNumber, String text) {}
}
