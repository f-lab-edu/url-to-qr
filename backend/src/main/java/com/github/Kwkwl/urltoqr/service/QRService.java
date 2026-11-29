package com.github.Kwkwl.urltoqr.service;

import com.github.Kwkwl.urltoqr.dto.QRCodeRequest;
import com.github.Kwkwl.urltoqr.dto.QRCodeResponse;
import com.github.Kwkwl.urltoqr.entity.QRCode;
import com.github.Kwkwl.urltoqr.repository.QRRepository;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import lombok.NoArgsConstructor;
import org.apache.commons.validator.routines.UrlValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import java.nio.file.FileAlreadyExistsException;

@Service
@NoArgsConstructor
public class QRService {
    private static int WIDTH = 512;
    private static int HEIGHT = 512;
    private static String FORMAT = "PNG";

    @Value("${qr.uploadPath}")
    String uploadPath;

    @Autowired
    private QRRepository qrRepository;

    public QRCodeResponse createQr(QRCodeRequest request) throws IllegalArgumentException, IOException, NoSuchAlgorithmException, WriterException {
        String url = request.getUrl();

        boolean isValidUrl = validateUrl(url);

        if(!isValidUrl) {
            throw new IllegalArgumentException("유효하지 않은 URL 입니다.");
        }

        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] hash = md.digest(url.getBytes(StandardCharsets.UTF_8));

        Optional<QRCode> optionalQRCode = qrRepository.findByUrlHash(hash);

        if (optionalQRCode.isPresent()) {
            QRCode qrCode = optionalQRCode.get();

            // 해시가 같더라도 원본 URL이 동일한지 확인
            if (!qrCode.getUrl().equals(url)) {
                throw new IllegalStateException(
                        "SHA-256 해시 충돌이 발생했습니다."
                );
            }

            String existingImagePath = qrCode.getImagePath();
            byte[] image = Files.readAllBytes(Path.of(existingImagePath));

            return new QRCodeResponse(qrCode.getImageName(), image);
        }

        StringBuilder stringBuilder = new StringBuilder();

        for(byte b : hash) {
            stringBuilder.append(String.format("%02x", b));
        }

        String imageName = stringBuilder.toString() + ".png";
        Path imagePath = Paths.get(uploadPath, imageName);

        QRCodeWriter qrCodeWriter = new QRCodeWriter();
        BitMatrix bitMatrix = qrCodeWriter.encode(url, BarcodeFormat.QR_CODE, WIDTH, HEIGHT);

        Path tempPath = Files.createTempFile(
                Paths.get(uploadPath),
                "qr-",
                ".tmp"
        );

        try {
            // 요청마다 독립적인 임시 파일에 QR 이미지 작성
            MatrixToImageWriter.writeToPath(
                    bitMatrix,
                    FORMAT,
                    tempPath
            );

            try {
                // 최종 파일이 없을 때만 게시
                Files.createLink(imagePath, tempPath);
            } catch (FileAlreadyExistsException e) {
                // 최종 PNG 파일이 이미 존재하므로 덮어쓰지 않고 재사용
            }
        } finally {
            Files.deleteIfExists(tempPath);
        }


        try {
            qrRepository.saveAndFlush(
                    new QRCode(url, hash, imageName, imagePath.toString())
            );
        } catch (DataIntegrityViolationException e) {
            Optional<QRCode> existingQr = qrRepository.findByUrlHash(hash);

            if (existingQr.isEmpty()) {
                throw e;
            }

            QRCode qrCode = existingQr.get();

            if (!qrCode.getUrl().equals(url)) {
                throw new IllegalStateException(
                        "SHA-256 해시 충돌이 발생했습니다.",
                        e
                );
            }

            byte[] existingImage = Files.readAllBytes(
                    Path.of(qrCode.getImagePath())
            );

            return new QRCodeResponse(qrCode.getImageName(), existingImage);
        }

        return new QRCodeResponse(imageName, Files.readAllBytes(imagePath));
    }

    public boolean validateUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }

        UrlValidator urlValidator = new UrlValidator(new String[]{"http", "https"});
        return urlValidator.isValid(url);
    }
}

