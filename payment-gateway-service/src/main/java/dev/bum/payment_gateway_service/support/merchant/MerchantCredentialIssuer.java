package dev.bum.payment_gateway_service.support.merchant;

import dev.bum.payment_gateway_service.jpa.merchant.Merchant;
import dev.bum.payment_gateway_service.jpa.merchant.MerchantJpaRepository;
import dev.bum.payment_gateway_service.security.merchant.MerchantCredentialKey;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

@RequiredArgsConstructor
class MerchantCredentialIssuer {

    private final MerchantJpaRepository merchants;

    @Transactional(rollbackFor = IOException.class)
    public void issue(long merchantId, String credentialKey, Path output) throws IOException {

        Merchant merchant = merchants.findByIdForUpdate(merchantId)
                .orElseThrow(() -> new IllegalArgumentException("발급 대상 가맹점이 없습니다."));
        merchant.changeCredentialHash(MerchantCredentialKey.hash(credentialKey));
        // 기존 SQL 처리 순서와 같이 DB 제약 위반을 파일 생성 전에 확인한다.
        merchants.flush();

        String config = "app.payment-gateway.merchant-id=" + merchantId + System.lineSeparator()
                + "app.payment-gateway.credential-key=" + credentialKey + System.lineSeparator();
        // 파일을 먼저 쓰고 커밋한다. 커밋 결과가 불확실하면 운영자가 파일과 DB 해시를 대조한다.
        Files.writeString(output, config, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
    }
}
