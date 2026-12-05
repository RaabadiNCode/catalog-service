package com.rnc.catalogservice.configuration;

import com.rnc.catalogservice.adapter.persistence.JpaCatalogRepository;
import com.rnc.catalogservice.application.port.out.CatalogRepository;
import com.rnc.catalogservice.application.service.CatalogService;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration(proxyBeanMethods = false)
public class CatalogConfiguration {
    @Bean
    CatalogRepository catalogRepository(EntityManagerFactory factory) {
        return new JpaCatalogRepository(SharedEntityManagerCreator.createSharedEntityManager(factory));
    }

    @Bean
    TransactionalCatalog catalog(CatalogRepository repository, PlatformTransactionManager transactions,
                                 @Value("${catalog.currency:INR}") String currency,
                                 @Value("${catalog.transaction.read-timeout-seconds:5}") int readTimeout,
                                 @Value("${catalog.transaction.write-timeout-seconds:10}") int writeTimeout) {
        return new TransactionalCatalog(new CatalogService(repository, Clock.systemUTC(), currency),
                transactions, readTimeout, writeTimeout);
    }
}
