package com.example.fshgen.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves the bundled static UI (HTML/CSS/JS) with no-cache headers so the browser always
 * fetches the latest version. This avoids stale UI being shown after the app is updated.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/index.html", "/app.js", "/styles.css")
                .addResourceLocations("classpath:/static/")
                .setCachePeriod(0);
    }
}
