package dev.bum.payment_gateway_service.support.merchant;

import dev.bum.payment_gateway_service.jpa.merchant.Merchant;
import dev.bum.payment_gateway_service.jpa.merchant.MerchantJpaRepository;
import dev.bum.payment_gateway_service.security.merchant.MerchantCredentialKey;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class MerchantCredentialIssueCommand {

    // HTTP 관리 API를 공개하지 않고 PG 운영자가 DB 권한으로 실행하는 일회성 발급 명령이다.
    private MerchantCredentialIssueCommand() {
    }

    // 원문 키는 새 로컬 설정 파일에만 제공한다.
    public static void main(String[] args) throws Exception {

        if (args.length != 3 || !args[0].matches("[1-9][0-9]{0,18}")) {
            throw new IllegalArgumentException("가맹점 코드, 키 접두사, 새 출력 파일 경로가 필요합니다.");
        }

        long merchantId = Long.parseLong(args[0]);
        String credentialKey = MerchantCredentialKey.generate(args[1]);
        Path output = Path.of(args[2]).toAbsolutePath().normalize();

        if (Files.exists(output) || !Files.isDirectory(output.getParent())) {
            throw new IllegalArgumentException("출력 파일은 기존 디렉터리 아래의 새 파일이어야 합니다.");
        }

        Map<String, Object> settings = Map.of(
                "spring.datasource.url", requiredEnvironment("PG_CREDENTIAL_DB_URL"),
                "spring.datasource.username", requiredEnvironment("PG_CREDENTIAL_DB_USER"),
                "spring.datasource.password", requiredEnvironment("PG_CREDENTIAL_DB_PASSWORD"),
                "spring.jpa.hibernate.ddl-auto", "none");
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            MutablePropertySources properties = context.getEnvironment().getPropertySources();
            properties.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
            properties.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
            properties.addFirst(new MapPropertySource("credentialDb", settings));
            context.register(CredentialJpaConfiguration.class);
            context.refresh();
            context.getBean(MerchantCredentialIssuer.class).issue(merchantId, credentialKey, output);
        }

        System.out.println("가맹점 키를 발급했습니다. 원문 키 설정 파일: " + output);
    }

    // DB 접속 비밀값은 명령행·소스·로그 대신 발급 프로세스 환경으로만 받는다.
    private static String requiredEnvironment(String name) {

        String value = System.getenv(name);

        if (value == null || value.isBlank()) {
            throw new IllegalStateException("발급 명령에 필요한 DB 환경 설정이 없습니다: " + name);
        }

        return value;
    }

    // 발급 명령에서만 이 설정을 등록해 PG 서버의 일반 구성과 분리한다.
    @ImportAutoConfiguration({DataSourceAutoConfiguration.class, HibernateJpaAutoConfiguration.class})
    @EntityScan(basePackageClasses = Merchant.class)
    @EnableJpaRepositories(basePackageClasses = MerchantJpaRepository.class)
    @EnableTransactionManagement
    static class CredentialJpaConfiguration {

        @Bean
        MerchantCredentialIssuer merchantCredentialIssuer(MerchantJpaRepository merchants) {
            return new MerchantCredentialIssuer(merchants);
        }
    }
}
