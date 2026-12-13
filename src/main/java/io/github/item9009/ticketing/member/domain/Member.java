package io.github.item9009.ticketing.member.domain;

import io.github.item9009.ticketing.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "member")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 255, nullable = false, unique = true)
    private String email;

    @Column(length = 100, nullable = false)
    private String password;

    @Column(length = 50, nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private Role role;

    private Member(String email, String encodedPassword, String name, Role role) {
        this.email = email;
        this.password = encodedPassword;
        this.name = name;
        this.role = role;
    }

    public static Member user(String email, String encodedPassword, String name) {
        return new Member(email, encodedPassword, name, Role.USER);
    }

    public static Member admin(String email, String encodedPassword, String name) {
        return new Member(email, encodedPassword, name, Role.ADMIN);
    }
}
