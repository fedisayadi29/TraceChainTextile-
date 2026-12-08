package com.tracechain.passport.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.tracechain.passport.client.trace.TraceClient;
import com.tracechain.passport.client.trace.TraceEventView;
import com.tracechain.passport.config.IntegrationProperties;
import com.tracechain.passport.dto.PassportResponse;
import com.tracechain.passport.dto.PublicPassportResponse;
import com.tracechain.passport.exception.ResourceNotFoundException;
import com.tracechain.passport.mapper.ProductMapper;
import com.tracechain.passport.model.CertificateStatus;
import com.tracechain.passport.model.Lot;
import com.tracechain.passport.model.Passport;
import com.tracechain.passport.model.Product;
import com.tracechain.passport.model.Recall;
import com.tracechain.passport.repository.LotRepository;
import com.tracechain.passport.repository.PassportRepository;
import com.tracechain.passport.repository.RecallRepository;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Passeport numérique : génération à la première consultation, QR code PNG, vue publique. */
@Service
public class PassportService {

    private static final int QR_SIZE_PX = 320;

    private final LotRepository lotRepository;
    private final PassportRepository passportRepository;
    private final RecallRepository recallRepository;
    private final ProductMapper productMapper;
    private final TraceClient traceClient;
    private final TraceabilityService traceabilityService;
    private final TransactionTemplate transactions;
    private final String publicBaseUrl;
    private final Clock clock;

    public PassportService(LotRepository lotRepository, PassportRepository passportRepository,
                           RecallRepository recallRepository, ProductMapper productMapper, TraceClient traceClient,
                           TraceabilityService traceabilityService, TransactionTemplate transactions,
                           IntegrationProperties properties, Clock clock) {
        this.lotRepository = lotRepository;
        this.passportRepository = passportRepository;
        this.recallRepository = recallRepository;
        this.productMapper = productMapper;
        this.traceClient = traceClient;
        this.traceabilityService = traceabilityService;
        this.transactions = transactions;
        this.publicBaseUrl = properties.passport().publicBaseUrl().replaceAll("/+$", "");
        this.clock = clock;
    }

    /**
     * Passeport du lot, créé à la première consultation avec l'URL publique du QR code. Création
     * idempotente (INSERT ... ON CONFLICT DO NOTHING) puis relecture : sûr en cas d'appels
     * simultanés, par exemple /passport et /passport/qr ouverts en même temps.
     */
    @Transactional
    public PassportResponse passport(Long lotId) {
        Lot lot = lotRepository.findById(lotId).orElseThrow(() -> new ResourceNotFoundException("lot", lotId));
        Passport passport = passportRepository.findByLotId(lotId).orElseGet(() -> {
            passportRepository.insertIfAbsent(lotId, publicBaseUrl + "/" + lot.getLotCode(),
                    clock.instant().truncatedTo(ChronoUnit.MICROS));
            return passportRepository.findByLotId(lotId).orElseThrow();
        });
        return new PassportResponse(lotId, lot.getLotCode(), productMapper.toResponse(lot.getProduct()), lot.getQuantity(),
                lot.getOriginCountry(), lot.getStatus(), passport.getQrPayload(), passport.getGeneratedAt());
    }

    /** QR code PNG encodant l'URL publique du passeport (correction d'erreur M, marge 1 module). */
    @Transactional
    public byte[] qrCode(Long lotId) {
        String url = passport(lotId).qrPayload();
        try {
            BitMatrix matrix = new QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, QR_SIZE_PX, QR_SIZE_PX,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 1));
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", png);
            return png.toByteArray();
        } catch (WriterException e) {
            throw new IllegalStateException("encodage QR impossible pour " + url, e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Vue publique (sans authentification) : produit, statut, rappel éventuel et étapes de
     * fabrication sans données internes. Lecture en base dans une transaction courte, puis
     * appel gRPC hors transaction.
     */
    public PublicPassportResponse publicPassport(String lotCode) {
        PublicSnapshot snapshot = transactions.execute(status -> {
            Lot lot = lotRepository.findByLotCode(lotCode)
                    .orElseThrow(() -> new ResourceNotFoundException("lot", lotCode));
            Product product = lot.getProduct();
            String recallReason = recallRepository.findFirstByLotIdOrderByCreatedAtDesc(lot.getId())
                    .map(Recall::getReason).orElse(null);
            return new PublicSnapshot(lot, product.getName(), product.getComposition(), recallReason);
        });
        List<PublicPassportResponse.Step> steps = traceClient.history(snapshot.lot().getId()).stream()
                .map(this::toStep).toList();
        Lot lot = snapshot.lot();
        return new PublicPassportResponse(lot.getLotCode(), snapshot.productName(), snapshot.composition(),
                lot.getOriginCountry(), lot.getStatus(), lot.isRecalled(), snapshot.recallReason(), steps);
    }

    private PublicPassportResponse.Step toStep(TraceEventView event) {
        Map<String, Object> payload = traceabilityService.payloadOf(event);
        Object certificate = payload.get("certificateStatus");
        return new PublicPassportResponse.Step(event.type(), (String) payload.get("site"),
                certificate == null ? null : CertificateStatus.valueOf(certificate.toString()), event.timestamp());
    }

    private record PublicSnapshot(Lot lot, String productName, String composition, String recallReason) {
    }
}
