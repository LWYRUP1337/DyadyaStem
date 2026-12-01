package com.dyadyastem.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.servlet.autoconfigure.MultipartProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.converter.ConverterFactory;
import org.springframework.format.FormatterRegistry;
import org.springframework.util.unit.DataSize;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.dyadyastem.domain.CodedEnum;

import jakarta.servlet.MultipartConfigElement;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AppProperties properties;

    public WebConfig(AppProperties properties) {
        this.properties = properties;
    }

    @Bean
    @ConditionalOnProperty(prefix = "spring.servlet.multipart", name = "enabled", matchIfMissing = true)
    public MultipartConfigElement multipartConfigElement(MultipartProperties properties) {
        MultipartConfigElement config = properties.createMultipartConfig();
        long maxFileSize = config.getMaxFileSize();
        long requestLimit = config.getMaxRequestSize();
        if (maxFileSize >= 0 && requestLimit >= 0) {
            requestLimit = Math.max(requestLimit, Math.addExact(maxFileSize, DataSize.ofKilobytes(64).toBytes()));
        }
        return new MultipartConfigElement(config.getLocation(), maxFileSize, requestLimit, config.getFileSizeThreshold());
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(properties.corsOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type")
                .exposedHeaders("Content-Disposition", "Retry-After");
    }

    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverterFactory(new CodedEnumConverterFactory());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final class CodedEnumConverterFactory implements ConverterFactory<String, CodedEnum> {

        @Override
        public <T extends CodedEnum> Converter<String, T> getConverter(Class<T> targetType) {
            return source -> (T) CodedEnum.fromCode((Class) targetType, source.trim());
        }
    }
}
