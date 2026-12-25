package lab.architecture.caching;

import org.springframework.boot.Banner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Dựng context không có web server cho các chương trình đo. */
final class LabContext {
    private LabContext() {
    }

    static ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(CachingLabApplication.class)
                .web(WebApplicationType.NONE)
                .bannerMode(Banner.Mode.OFF)
                .properties("logging.level.root=WARN")
                .run();
    }
}
