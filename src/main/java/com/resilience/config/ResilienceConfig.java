package com.resilience.config;

import com.resilience.service.AuditService;
import com.resilience.service.InvoiceService;
import com.resilience.service.NotificationService;
import com.resilience.service.PaymentService;
import com.resilience.service.ReactiveInventoryService;
import com.resilience.service.ShippingService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

@Configuration
@EnableResilientMethods
public class ResilienceConfig {

    @Bean
    public NotificationService notificationService() {
        return new NotificationService();
    }

    @Bean
    public ShippingService shippingService() {
        return new ShippingService();
    }

    @Bean
    public PaymentService paymentService() {
        return new PaymentService();
    }

    @Bean
    public InvoiceService invoiceService() {
        return new InvoiceService();
    }

    @Bean
    public ReactiveInventoryService reactiveInventoryService() {
        return new ReactiveInventoryService();
    }

    @Bean
    public AuditService auditService() {
        return new AuditService();
    }
}
