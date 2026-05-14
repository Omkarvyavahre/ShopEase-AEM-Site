package com.nbc.ubd.caf.core.utilities;

import com.nbc.ubd.caf.core.config.EncryptionConfig;
import org.apache.sling.api.resource.ResourceResolver;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CAFUtilsTest {

    @Mock
    private ResourceResolver resourceResolver;

    @Mock
    private EncryptionConfig encryptionConfig;

    @Nested
    class EncryptionUtilTest {
        @Test
        void testHashWithSHA256WithSalt() {
            // Arrange
            String salt = "testSalt";
            String input = "testInput";
            String expectedHash = "7ebeb3baa19a6a9e30a7fd44768bfae49387f140253934fe0fd36151a9a9c8e7";
            when(encryptionConfig.getEncryption_salt()).thenReturn(salt);

            // Act
            String actualHash = CAFUtils.EncryptionUtil.hashWithSHA256(input, encryptionConfig);

            // Assert
            assertNotNull(actualHash, "Hash result should not be null.");
            assertEquals(expectedHash, actualHash, "Hashes should match.");
        }

        @Test
        void testHashWithSHA256EmptySalt() {
            // Arrange
            String input = "testInput";
            String expectedHash = "e0b759f336aefd2ff5b31534f23d98cedfdca407850ba5c6c99502c424441ab7";

            // Act
            String actualHash = CAFUtils.EncryptionUtil.hashWithSHA256(input, encryptionConfig);

            // Assert
            assertNotNull(actualHash, "Hash result should not be null.");
            assertEquals(expectedHash, actualHash, "Hashes should match.");
        }

        @Test
        void testHashWithSHA256ForNullInput() {
            // Arrange
            String input = null;

            // Act
            String actualHash = CAFUtils.EncryptionUtil.hashWithSHA256(input, encryptionConfig);

            // Assert
            assertNull(actualHash, "Hash result should be null for null input.");
        }
    }
}
