package com.example.PersonalDiaryApplication.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;
import java.time.Duration;

@Configuration
public class HttpClientConfig {

    @Bean
    public RestTemplate restTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(5)); // соединения не дольше 5 секунд
        f.setReadTimeout(Duration.ofSeconds(8));    // ответ не дольше 8 секунд
        return new RestTemplate(f);
    }
}