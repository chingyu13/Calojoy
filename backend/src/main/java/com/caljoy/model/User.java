package com.caljoy.model;

import java.io.Serial;
import java.io.Serializable;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.SourceType;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.caljoy.model.enums.Gender;
import com.caljoy.model.enums.NutritionGoal;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Past;

@Getter
@Setter
@Entity
@Table(name = "users")
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    @Email
    @NotNull
    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(unique = true, length = 25)
    private String username;

    @Column(length = 100)
    private String name;

    @Column(length = 30)
    private String mobile;

    @Enumerated(EnumType.STRING)
    @Column(name = "bio_gender", length = 20)
    private Gender bioGender;

    @Past
    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @DecimalMin(value = "0.01")
    @DecimalMax(value = "250.00")
    @Column(name = "height_cm")
    private Double heightCm;

    @DecimalMin(value = "0.01")
    @DecimalMax(value = "250.00")
    @Column(name = "weight_kg")
    private Double weightKg;

    // NULL for users saved before goals existed; read as NUTRITION_BALANCE.
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private NutritionGoal goal;

    // Profile picture, "expression:tone:lookX,lookY"; NULL shows the default face.
    @Column(length = 40)
    private String avatar;

    // Only the seeded admin account; NULL for everyone else.
    @Column(name = "is_admin")
    private Boolean admin;

    @ManyToOne
    @JoinColumn(name = "city_id")
    private Location city;

    @NotNull
    @Column(name = "password_hash", nullable = false, length = 255)
    private String password;

    @OneToOne
    @JoinColumns(value = {
        @JoinColumn(
            name = "user_id",
            referencedColumnName = "user_id",
            insertable = false,
            updatable = false
        ),
        @JoinColumn(
            name = "latest_nutrition_at",
            referencedColumnName = "calculated_at",
            insertable = false,
            updatable = false
        )
    }, foreignKey = @ForeignKey(name = "fk_users_latest_nutrition_target"))
    private NutritionTarget nutritionTarget;

    @Column(name = "latest_nutrition_at")
    private LocalDateTime latestNutritionAt;

    @CreationTimestamp(source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp(source = SourceType.DB)
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Boolean.TRUE.equals(admin)
            ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
            : List.of();
    }

    // The authenticated session needs identity and role, without a password hash or JPA associations.
    @Serial
    private Object writeReplace() {
        return new SessionPrincipal(id, email, username, admin);
    }

    private record SessionPrincipal(Long id, String email, String username, Boolean admin) implements Serializable {
        @Serial
        private Object readResolve() {
            User principal = new User();
            principal.setId(id);
            principal.setEmail(email);
            principal.setUsername(username);
            principal.setAdmin(admin);
            return principal;
        }
    }
}
