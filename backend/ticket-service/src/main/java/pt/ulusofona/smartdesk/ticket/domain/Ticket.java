package pt.ulusofona.smartdesk.ticket.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import pt.ulusofona.smartdesk.ticket.exception.TicketStateException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "requester_id", nullable = false, updatable = false)
    private Long requesterId;

    @Column(name = "assignee_id")
    private Long assigneeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status;

    @Column(columnDefinition = "TEXT")
    private String resolution;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    @OneToMany(mappedBy = "ticket", cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @OrderBy("id ASC")
    @SuppressWarnings({"CanBeFinal", "FieldMayBeFinal"}) // Hibernate replaces the list with a managed collection.
    private List<TicketHistory> history = new ArrayList<>();

    protected Ticket() {
        // Required by JPA.
    }

    public Ticket(String title, String description, long requesterId) {
        requirePositiveId(requesterId);
        this.title = validateText(title, "Title", 5, 150);
        this.description = validateText(description, "Description", 10, 4000);
        this.requesterId = requesterId;
        createdAt = Instant.now();
        changeStatus(TicketStatus.OPEN, requesterId, createdAt);
    }

    public void assignTo(long technicianId) {
        requirePositiveId(technicianId);
        if (status != TicketStatus.OPEN) {
            throw new TicketStateException("Only open tickets can be assigned");
        }
        assigneeId = technicianId;
        changeStatus(TicketStatus.IN_PROGRESS, technicianId, Instant.now());
    }

    public void resolve(long technicianId, String resolution) {
        requirePositiveId(technicianId);
        if (status != TicketStatus.IN_PROGRESS) {
            throw new TicketStateException("Only tickets in progress can be resolved");
        }
        if (!assigneeId.equals(technicianId)) {
            throw new IllegalStateException("Only the assigned technician can resolve this ticket");
        }
        this.resolution = validateText(resolution, "Resolution", 10, 4000);
        resolvedAt = Instant.now();
        changeStatus(TicketStatus.RESOLVED, technicianId, resolvedAt);
    }

    private void changeStatus(TicketStatus next, long actorId, Instant timestamp) {
        history.add(new TicketHistory(this, actorId, status, next, timestamp));
        status = next;
        updatedAt = timestamp;
    }

    private static void requirePositiveId(long id) {
        if (id <= 0) {
            throw new IllegalArgumentException("User ID must be positive");
        }
    }

    private static String validateText(String value, String field, int min, int max) {
        String text = value == null ? "" : value.strip();
        if (text.length() < min || text.length() > max) {
            throw new IllegalArgumentException(field + " must contain " + min + " to " + max + " characters");
        }
        return text;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Long getRequesterId() {
        return requesterId;
    }

    public Long getAssigneeId() {
        return assigneeId;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public String getResolution() {
        return resolution;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public Long getVersion() {
        return version;
    }

    public List<TicketHistory> getHistory() {
        return List.copyOf(history);
    }
}
