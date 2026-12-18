package com.uni.iam.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;

/**
 * ENTITY LAYER
 * Teacher — extends User with faculty-specific fields.
 * Maps to the "teachers" table (JOINED strategy).
 */
@Entity
@Table(name = "teachers")
@PrimaryKeyJoinColumn(name = "user_id", referencedColumnName = "id")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@ToString(callSuper = true)
public class Teacher extends User {

    @Column(name = "office_location", length = 50)
    private String officeLocation;

    @Column(name = "salary", precision = 10, scale = 2)
    private BigDecimal salary;

    /** Department id in academic-core. NULL until the teacher picks one; can then only be changed by an admin. */
    @Column(name = "department_id")
    private Long departmentId;

    /** Name of the department at the time it was chosen (snapshot, avoids a call to academic-core on every read). */
    @Column(name = "department_name", length = 100)
    private String departmentName;
}
