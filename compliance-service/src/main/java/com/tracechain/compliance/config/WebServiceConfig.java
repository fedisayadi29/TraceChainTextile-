package com.tracechain.compliance.config;

import com.tracechain.compliance.ws.ComplianceEndpoint;
import com.tracechain.compliance.ws.ComplianceFaultResolver;
import com.tracechain.compliance.ws.LatencyInterceptor;
import java.time.Clock;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.config.annotation.WsConfigurer;
import org.springframework.ws.server.EndpointInterceptor;
import org.springframework.ws.soap.server.endpoint.interceptor.PayloadValidatingInterceptor;
import org.springframework.ws.wsdl.wsdl11.DefaultWsdl11Definition;
import org.springframework.xml.xsd.SimpleXsdSchema;
import org.springframework.xml.xsd.XsdSchema;

/**
 * Contract-first : le XSD partagé (embarqué sous xsd/compliance.xsd) produit le WSDL publié sur
 * /ws/compliance.wsdl (étape 3) et valide chaque requête et chaque réponse.
 * Pas de @EnableWs : Spring Boot l'applique lui-même et reprend ce WsConfigurer ; le déclarer
 * ici désactiverait l'auto-configuration, donc l'enregistrement du MessageDispatcherServlet.
 */
@Configuration(proxyBeanMethods = false)
public class WebServiceConfig implements WsConfigurer {

    /** Paquet des classes JAXB générées depuis contracts/soap/compliance.xsd. */
    static final String JAXB_PACKAGE = "com.tracechain.soap.compliance.v1";
    /** Copie de contracts/soap/compliance.xsd placée dans le jar par le pom. */
    static final String XSD_LOCATION = "xsd/compliance.xsd";

    private final ComplianceProperties properties;

    public WebServiceConfig(ComplianceProperties properties) {
        this.properties = properties;
    }

    @Bean
    public XsdSchema complianceSchema() {
        return new SimpleXsdSchema(new ClassPathResource(XSD_LOCATION));
    }

    /** WSDL 1.1 généré : nom du bean « compliance » -> /ws/compliance.wsdl. */
    @Bean(name = "compliance")
    public DefaultWsdl11Definition compliance(XsdSchema complianceSchema) {
        DefaultWsdl11Definition definition = new DefaultWsdl11Definition();
        definition.setPortTypeName("CompliancePort");
        definition.setServiceName("ComplianceService");
        definition.setLocationUri("/ws");
        definition.setTargetNamespace(ComplianceEndpoint.NAMESPACE);
        definition.setSchema(complianceSchema);
        return definition;
    }

    /** Sérialisation du détail des fautes SOAP (les réponses passent par les annotations JAXB). */
    @Bean
    public Jaxb2Marshaller complianceMarshaller() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath(JAXB_PACKAGE);
        return marshaller;
    }

    @Bean
    public ComplianceFaultResolver complianceFaultResolver(Jaxb2Marshaller complianceMarshaller) {
        return new ComplianceFaultResolver(complianceMarshaller);
    }

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }

    @Override
    public void addInterceptors(List<EndpointInterceptor> interceptors) {
        PayloadValidatingInterceptor validation = new PayloadValidatingInterceptor();
        validation.setSchema(new ClassPathResource(XSD_LOCATION));
        validation.setValidateRequest(true);
        validation.setValidateResponse(true);
        try {
            // Hors conteneur de beans : initialisation explicite (compile le schéma)
            validation.afterPropertiesSet();
        } catch (Exception e) {
            throw new IllegalStateException("schéma " + XSD_LOCATION + " illisible", e);
        }
        interceptors.add(validation);
        interceptors.add(new LatencyInterceptor(properties.latency()));
    }
}
