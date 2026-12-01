package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProductionSettingsTest {
    private MockEnvironment valid() {
        return new MockEnvironment().withProperty("dimpage.base-url","https://dimpage.example.test")
            .withProperty("server.servlet.session.cookie.secure","true").withProperty("dimpage.mail.mode","smtp").withProperty("dimpage.admin.mfa-key",java.util.Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes()));
    }
    @Test
    void acceptsSecureProductionSettings() { assertDoesNotThrow(()->new ProductionSettings(valid())); }
    @Test
    void refusesInsecureLinksCookiesAndDevelopmentMail() {
        assertThrows(IllegalStateException.class,()->new ProductionSettings(valid().withProperty("dimpage.admin.mfa-key","")));
        assertThrows(IllegalStateException.class,()->new ProductionSettings(valid().withProperty("dimpage.base-url","http://example.test")));
        assertThrows(IllegalStateException.class,()->new ProductionSettings(valid().withProperty("server.servlet.session.cookie.secure","false")));
        assertThrows(IllegalStateException.class,()->new ProductionSettings(valid().withProperty("dimpage.mail.mode","file")));
        assertThrows(IllegalStateException.class,()->new ProductionSettings(valid().withProperty("dimpage.base-url","https://example.test/?unexpected=query")));
    }
}
