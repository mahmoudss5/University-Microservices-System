package UnitSystem.demo.DataAccessLayer.Dto.Message;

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
public class MessageResponse implements Serializable {

    // Cached in Redis with the default JDK serializer, so this DTO must be Serializable
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long courseId;
    private String courseName;
    private Long senderId;
    private String senderName;
    private String content;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
