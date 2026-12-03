package com.eduhub.telemetry.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "app_profile")
@Getter
@Setter
@NoArgsConstructor
public class AppProfile {
    @Id
    private Long id;

    @Column(name = "nickname", length = 40)
    private String nickname;

    @Column(name = "full_name", length = 100)
    private String fullName;

    @Lob
    @Column(name = "avatar_data")
    private byte[] avatarData;

    @Column(name = "avatar_content_type", length = 30)
    private String avatarContentType;
}
