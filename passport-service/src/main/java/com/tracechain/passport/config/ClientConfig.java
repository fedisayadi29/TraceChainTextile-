package com.tracechain.passport.config;

import com.tracechain.grpc.trace.v1.TraceServiceGrpc;
import com.tracechain.passport.client.compliance.TracePropagationInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.client.support.interceptor.ClientInterceptor;
import org.springframework.ws.transport.http.JdkHttpClientMessageSender;

/** Clients des deux appels inter-services : gRPC (trace-service) et SOAP (compliance-service). */
@Configuration(proxyBeanMethods = false)
public class ClientConfig {

    /** Paquet des classes JAXB générées depuis contracts/soap/compliance.xsd. */
    static final String COMPLIANCE_JAXB_PACKAGE = "com.tracechain.soap.compliance.v1";

    /** Stub bloquant sur le canal « trace » (cible définie par spring.grpc.client.channel.trace). */
    @Bean
    public TraceServiceGrpc.TraceServiceBlockingStub traceStub(GrpcChannelFactory channels) {
        return TraceServiceGrpc.newBlockingStub(channels.createChannel("trace"));
    }

    @Bean
    public Jaxb2Marshaller complianceMarshaller() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath(COMPLIANCE_JAXB_PACKAGE);
        return marshaller;
    }

    /**
     * Transport HTTP avec timeouts explicites : connexion 2 s, lecture 3 s (par défaut). Déclaré
     * comme bean : Spring appelle afterPropertiesSet(), qui crée le client HTTP du JDK.
     */
    @Bean
    public JdkHttpClientMessageSender complianceMessageSender(IntegrationProperties properties) {
        JdkHttpClientMessageSender sender = new JdkHttpClientMessageSender();
        sender.setConnectionTimeout(properties.compliance().connectTimeout());
        sender.setRequestTimeout(properties.compliance().readTimeout());
        return sender;
    }

    @Bean
    public WebServiceTemplate complianceTemplate(Jaxb2Marshaller complianceMarshaller,
                                                 JdkHttpClientMessageSender complianceMessageSender,
                                                 TracePropagationInterceptor tracePropagationInterceptor,
                                                 IntegrationProperties properties) {
        WebServiceTemplate template = new WebServiceTemplate(complianceMarshaller);
        template.setMessageSender(complianceMessageSender);
        // Le traceId de la requête REST suit l'appel SOAP jusqu'au compliance-service
        template.setInterceptors(new ClientInterceptor[] {tracePropagationInterceptor});
        template.setDefaultUri(properties.compliance().uri());
        return template;
    }
}
