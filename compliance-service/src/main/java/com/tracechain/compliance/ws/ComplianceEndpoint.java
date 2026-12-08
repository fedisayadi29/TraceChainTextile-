package com.tracechain.compliance.ws;

import com.tracechain.compliance.mapper.ComplianceMapper;
import com.tracechain.compliance.service.CertificateService;
import com.tracechain.compliance.service.SupplierService;
import com.tracechain.soap.compliance.v1.GetSupplierDeclarationRequest;
import com.tracechain.soap.compliance.v1.GetSupplierDeclarationResponse;
import com.tracechain.soap.compliance.v1.VerifyCertificateRequest;
import com.tracechain.soap.compliance.v1.VerifyCertificateResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

/**
 * Endpoints SOAP des deux opérations du contrat (étape 4 du contract-first). Les fautes métier
 * sont levées par les services et traduites par {@link ComplianceFaultResolver}.
 */
@Endpoint
public class ComplianceEndpoint {

    public static final String NAMESPACE = "https://tracechain.example/compliance/v1";

    private static final Logger log = LoggerFactory.getLogger(ComplianceEndpoint.class);

    private final CertificateService certificateService;
    private final SupplierService supplierService;
    private final ComplianceMapper mapper;

    public ComplianceEndpoint(CertificateService certificateService, SupplierService supplierService,
                              ComplianceMapper mapper) {
        this.certificateService = certificateService;
        this.supplierService = supplierService;
        this.mapper = mapper;
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "VerifyCertificateRequest")
    @ResponsePayload
    public VerifyCertificateResponse verifyCertificate(@RequestPayload VerifyCertificateRequest request) {
        VerifyCertificateResponse response = mapper.toResponse(certificateService.verify(request.getCertificateId()));
        log.info("VerifyCertificate {} -> valid={}", request.getCertificateId(), response.isValid());
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "GetSupplierDeclarationRequest")
    @ResponsePayload
    public GetSupplierDeclarationResponse supplierDeclaration(@RequestPayload GetSupplierDeclarationRequest request) {
        GetSupplierDeclarationResponse response = mapper.toResponse(supplierService.declaration(request.getSupplierId()));
        log.info("GetSupplierDeclaration {} -> {} matière(s)", request.getSupplierId(),
                response.getDeclaredMaterials().getMaterial().size());
        return response;
    }
}
