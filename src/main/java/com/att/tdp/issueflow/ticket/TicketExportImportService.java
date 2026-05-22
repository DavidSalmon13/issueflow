package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.project.ProjectService;
import com.att.tdp.issueflow.ticket.dto.ImportResult;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TicketExportImportService {

    private static final String[] HEADERS = {"id", "title", "description", "status", "priority", "type", "assigneeId"};

    private final TicketRepository ticketRepository;
    private final ProjectService projectService;
    private final AuditLogService auditLogService;

    public byte[] exportCsv(Long projectId) throws IOException {
        List<Ticket> tickets = ticketRepository.findAllByProjectIdAndDeletedAtIsNull(projectId);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (CSVPrinter printer = new CSVPrinter(
                new OutputStreamWriter(out, StandardCharsets.UTF_8),
                CSVFormat.DEFAULT.builder().setHeader(HEADERS).build())) {

            for (Ticket t : tickets) {
                printer.printRecord(
                        t.getId(),
                        t.getTitle(),
                        t.getDescription(),
                        t.getStatus(),
                        t.getPriority(),
                        t.getType(),
                        t.getAssigneeId()
                );
            }
        }
        return out.toByteArray();
    }

    public ImportResult importCsv(java.io.InputStream inputStream, Long projectId) throws IOException {
        projectService.findActiveOrThrow(projectId);

        int created = 0;
        List<String> errors = new ArrayList<>();

        try (Reader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader(HEADERS)
                     .setSkipHeaderRecord(true)
                     .build()
                     .parse(reader)) {

            int rowNum = 1;
            for (CSVRecord record : parser) {
                try {
                    String title = record.get("title");
                    if (title == null || title.isBlank()) {
                        errors.add("Row " + rowNum + ": title is required");
                        rowNum++;
                        continue;
                    }

                    TicketStatus status = TicketStatus.valueOf(record.get("status").trim().toUpperCase());
                    TicketPriority priority = TicketPriority.valueOf(record.get("priority").trim().toUpperCase());
                    TicketType type = TicketType.valueOf(record.get("type").trim().toUpperCase());

                    String assigneeRaw = record.get("assigneeId");
                    Long assigneeId = (assigneeRaw != null && !assigneeRaw.isBlank())
                            ? Long.parseLong(assigneeRaw.trim()) : null;

                    String description = record.get("description");

                    Ticket ticket = Ticket.builder()
                            .title(title.trim())
                            .description(description != null && !description.isBlank() ? description.trim() : null)
                            .status(status)
                            .priority(priority)
                            .type(type)
                            .projectId(projectId)
                            .assigneeId(assigneeId)
                            .build();

                    ticketRepository.save(ticket);
                    auditLogService.log("TICKET", ticket.getId(), "CREATE", "SYSTEM", null,
                            Map.of("title", ticket.getTitle(), "source", "CSV_IMPORT"));
                    created++;
                } catch (Exception e) {
                    errors.add("Row " + rowNum + ": " + e.getMessage());
                }
                rowNum++;
            }
        }

        return ImportResult.builder()
                .created(created)
                .failed(errors.size())
                .errors(errors)
                .build();
    }
}
