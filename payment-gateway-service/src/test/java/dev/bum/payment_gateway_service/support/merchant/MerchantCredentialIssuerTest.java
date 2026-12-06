package dev.bum.payment_gateway_service.support.merchant;

import dev.bum.payment_gateway_service.jpa.merchant.Merchant;
import dev.bum.payment_gateway_service.jpa.merchant.MerchantJpaRepository;
import dev.bum.payment_gateway_service.security.merchant.MerchantCredentialKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.dao.DataIntegrityViolationException;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MerchantCredentialIssuerTest {

    @TempDir
    private Path directory;

    private AnnotationConfigApplicationContext context;
    private MerchantJpaRepository merchants;
    private MerchantCredentialIssuer issuer;

    @BeforeEach
    void setUp() {

        context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("testDb", Map.of(
                "spring.datasource.url", "jdbc:h2:mem:merchant-credential-issuer",
                "spring.jpa.hibernate.ddl-auto", "create-drop")));
        context.register(MerchantCredentialIssueCommand.CredentialJpaConfiguration.class);
        context.refresh();
        merchants = context.getBean(MerchantJpaRepository.class);
        issuer = context.getBean(MerchantCredentialIssuer.class);
    }

    @AfterEach
    void tearDown() {

        context.close();
    }

    @Test
    void writesCredentialFileAndCommitsNewHash() throws Exception {

        Merchant merchant = registerMerchant("Merchant A", MerchantCredentialKey.generate("old"));
        String newKey = MerchantCredentialKey.generate("new");
        Path output = directory.resolve("credential.properties");

        issuer.issue(merchant.getMerchantId(), newKey, output);

        assertThat(Files.readString(output)).contains(
                "app.payment-gateway.merchant-id=" + merchant.getMerchantId() + System.lineSeparator(),
                "app.payment-gateway.credential-key=" + newKey + System.lineSeparator());
        assertThat(merchants.findById(merchant.getMerchantId()).orElseThrow().getCredentialHash())
                .isEqualTo(MerchantCredentialKey.hash(newKey));
    }

    @Test
    void rollsBackHashWhenOutputFileCannotBeCreated() throws Exception {

        String oldKey = MerchantCredentialKey.generate("old");
        Merchant merchant = registerMerchant("Merchant A", oldKey);
        String newKey = MerchantCredentialKey.generate("new");
        Path output = Files.writeString(directory.resolve("credential.properties"), "existing file");

        assertThatThrownBy(() -> issuer.issue(merchant.getMerchantId(), newKey, output))
                .isInstanceOf(FileAlreadyExistsException.class);

        assertThat(Files.readString(output)).isEqualTo("existing file");
        assertThat(merchants.findById(merchant.getMerchantId()).orElseThrow().getCredentialHash())
                .isEqualTo(MerchantCredentialKey.hash(oldKey));
    }

    @Test
    void rejectsDuplicateHashBeforeCreatingOutputFile() {

        String existingKey = MerchantCredentialKey.generate("existing");
        registerMerchant("Merchant A", existingKey);
        Merchant merchant = registerMerchant("Merchant B", MerchantCredentialKey.generate("old"));
        Path output = directory.resolve("credential.properties");

        assertThatThrownBy(() -> issuer.issue(merchant.getMerchantId(), existingKey, output))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(output).doesNotExist();
    }

    private Merchant registerMerchant(String name, String key) {

        return merchants.save(Merchant.register(name, MerchantCredentialKey.hash(key), "PAYMENT_NOTIFICATION_V1", "default"));
    }
}
