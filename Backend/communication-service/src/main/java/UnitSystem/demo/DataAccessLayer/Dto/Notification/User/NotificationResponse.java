package UnitSystem.demo.DataAccessLayer.Dto.Notification.User;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class NotificationResponse implements Serializable {

    // Cached in Redis with the default JDK serializer, so this DTO must be Serializable
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long recipientId;
    private String recipientName;
    private String title;
    private String message;
    private String type;
    private boolean isRead;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
