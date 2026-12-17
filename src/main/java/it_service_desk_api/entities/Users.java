package it_service_desk_api.entities;

import it_service_desk_api.entities.enums.Roles;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Entity (name = "users")
public class Users {
    @Id
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long id;

    @Column (nullable = false)
    private String name;

    @Column (nullable = false, unique = true)
    private String email;

    @Column (nullable = false)
    private String password;

    @Enumerated (EnumType.STRING)
    @Column (nullable = false)
    private Roles role;

    // Disabled accounts keep their history but cannot log in or use tokens they already have.
    // "disabled" (not "enabled") so ddl-auto fills existing rows with false, keeping them active.
    @Column (nullable = false)
    private boolean disabled;

    public Users (String name, String email, String password, Roles role) {
        this.name = name;
        this.email = email;
        this.password = password;
        this.role = role;
    } // end of constructor

} // end of class body