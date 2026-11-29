package com.github.Kwkwl.urltoqr.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "qrcode")
@Getter
@NoArgsConstructor
public class QRCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 2048)
    private String url;

    @Column(name = "url_hash", columnDefinition = "BINARY(32)")
    private byte[] urlHash;

    @Column(nullable = false, length = 2048)
    private String imageName;

    @Column(nullable = false)
    private String imagePath;

    public QRCode(
            String url,
            byte[] urlHash,
            String imageName,
            String imagePath
    ) {
        this.url = url;
        this.urlHash = urlHash;
        this.imageName = imageName;
        this.imagePath = imagePath;
    }
}
