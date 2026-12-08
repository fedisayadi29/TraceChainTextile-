package com.tracechain.compliance.mapper;

import com.tracechain.compliance.model.Certificate;
import com.tracechain.compliance.model.DeclaredMaterialEntry;
import com.tracechain.compliance.model.Supplier;
import com.tracechain.soap.compliance.v1.DeclaredMaterial;
import com.tracechain.soap.compliance.v1.GetSupplierDeclarationResponse;
import com.tracechain.soap.compliance.v1.ObjectFactory;
import com.tracechain.soap.compliance.v1.VerifyCertificateResponse;
import java.time.LocalDate;
import javax.xml.datatype.DatatypeFactory;
import javax.xml.datatype.XMLGregorianCalendar;
import org.springframework.stereotype.Component;

/** Entités JPA -> messages JAXB du contrat : aucune entité n'est exposée telle quelle. */
@Component
public class ComplianceMapper {

    private final ObjectFactory factory = new ObjectFactory();
    private final DatatypeFactory datatypes = DatatypeFactory.newDefaultInstance();

    public VerifyCertificateResponse toResponse(Certificate certificate) {
        VerifyCertificateResponse response = factory.createVerifyCertificateResponse();
        response.setCertificateId(certificate.getCertificateId());
        response.setValid(!certificate.isRevoked());
        response.setIssuer(certificate.getIssuer());
        response.setExpiryDate(date(certificate.getExpiryDate()));
        return response;
    }

    public GetSupplierDeclarationResponse toResponse(Supplier supplier) {
        GetSupplierDeclarationResponse response = factory.createGetSupplierDeclarationResponse();
        response.setSupplierId(supplier.getSupplierId());
        response.setSupplierName(supplier.getName());
        response.setCountry(supplier.getCountry());
        GetSupplierDeclarationResponse.DeclaredMaterials materials =
                factory.createGetSupplierDeclarationResponseDeclaredMaterials();
        supplier.getMaterials().forEach(entry -> materials.getMaterial().add(toMaterial(entry)));
        response.setDeclaredMaterials(materials);
        response.setDeclarationDate(date(supplier.getDeclarationDate()));
        return response;
    }

    private DeclaredMaterial toMaterial(DeclaredMaterialEntry entry) {
        DeclaredMaterial material = factory.createDeclaredMaterial();
        material.setName(entry.getName());
        material.setPercentage(entry.getPercentage());
        material.setOriginCountry(entry.getOriginCountry());
        return material;
    }

    /** xs:date sans fuseau horaire (AAAA-MM-JJ). */
    private XMLGregorianCalendar date(LocalDate day) {
        return datatypes.newXMLGregorianCalendar(day.toString());
    }
}
