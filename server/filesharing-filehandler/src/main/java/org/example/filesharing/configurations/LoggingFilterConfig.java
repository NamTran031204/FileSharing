package org.example.filesharing.configurations;

import com.file.service.filesharing.core.logging.KpiProperties;
import com.file.service.filesharing.core.logging.KpiPublisher;
import org.example.filesharing.filters.RequestKpiFilter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** Dang ky RequestKpiFilter o vi tri ngoai cung, truoc springSecurityFilterChain. */
@Configuration
public class LoggingFilterConfig {

    @Bean
    public FilterRegistrationBean<RequestKpiFilter> requestKpiFilterRegistration(
            ObjectProvider<KpiPublisher> publisher, ObjectProvider<KpiProperties> props) {
        FilterRegistrationBean<RequestKpiFilter> reg = new FilterRegistrationBean<>(
                new RequestKpiFilter(publisher.getIfAvailable(), props.getIfAvailable(KpiProperties::new)));
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE);
        reg.addUrlPatterns("/*");
        return reg;
    }
}
