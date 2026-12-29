package lab.security.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CustomerVaultTest {
    private static final String PHONE = "0900000001";
    private final CustomerVault vault = new CustomerVault(new byte[32], new byte[] {7});

    @Test
    void sameValueEncryptsDifferentlyButHashesTheSame() {
        assertThat(vault.encrypt(1, PHONE)).isNotEqualTo(vault.encrypt(1, PHONE));
        assertThat(vault.lookupHash(PHONE)).isEqualTo(vault.lookupHash(PHONE));
    }

    @Test
    void cipherTextCopiedToAnotherCustomerIsRejected() {
        byte[] ofFirst = vault.encrypt(1, PHONE);
        vault.encrypt(2, "0900000002");
        assertThatThrownBy(() -> vault.decrypt(2, ofFirst)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void forgettingTheKeyMakesOldBackupsUnreadable() {
        byte[] inOldBackup = vault.encrypt(1, PHONE);
        byte[] otherCustomer = vault.encrypt(2, "0900000002");
        assertThat(vault.decrypt(1, inOldBackup)).hasValue(PHONE);

        vault.forget(1);
        assertThat(vault.decrypt(1, inOldBackup)).isEmpty();
        assertThat(vault.decrypt(2, otherCustomer)).hasValue("0900000002");
    }
}
