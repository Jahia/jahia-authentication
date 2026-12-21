package org.jahia.modules.jahiaauth.impl;

import org.jahia.modules.jahiaauth.service.ConnectorConfig;
import org.jahia.modules.jahiaauth.service.ConnectorPropertyInfo;
import org.jahia.modules.jahiaauth.service.ConnectorService;
import org.jahia.modules.jahiaauth.service.JahiaAuthConstants;
import org.jahia.modules.jahiaauth.service.Settings;
import org.jahia.modules.jahiaauth.service.SettingsService;
import org.junit.Before;
import org.junit.Test;

import javax.servlet.http.HttpServletRequest;
import java.lang.reflect.Proxy;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LoginEntryServiceImplTest {
    private static final String SITE = "digitall";
    private static final String SAML = "Saml";
    private static final String OIDC = "OidcConnector";

    private final FakeSettingsService settings = new FakeSettingsService();
    private final LoginEntryServiceImpl service = new LoginEntryServiceImpl();

    @Before
    public void setUp() {
        service.setSettingsService(settings);
    }

    @Test
    public void listsTheEnabledConnectorsWhoseModuleIsStartedSortedByName() {
        configure(SAML, true);
        configure(OIDC, true);
        configure("GoogleApi20", false);
        configure("FacebookApi", true);
        register(SAML, LoginEntryServiceImplTest::samlEntry);
        register(OIDC, returnUrl -> Optional.empty());
        register("GoogleApi20", returnUrl -> Optional.empty());

        assertEquals(List.of(OIDC, SAML), service.getEnabledConnectors(SITE));
    }

    @Test
    public void listsNoConnectorForASiteWithoutSettings() {
        register(SAML, LoginEntryServiceImplTest::samlEntry);

        assertTrue(service.getEnabledConnectors("other").isEmpty());
        assertTrue(service.getEnabledConnectors(null).isEmpty());
    }

    @Test
    public void listsNoConnectorOnceItsModuleStops() {
        configure(SAML, true);
        TestConnector saml = register(SAML, LoginEntryServiceImplTest::samlEntry);

        service.unbindConnectorService(saml, properties(SAML));

        assertTrue(service.getEnabledConnectors(SITE).isEmpty());
        assertFalse(service.getLoginEntryUrl(SITE, SAML, request("/dx"), null).isPresent());
    }

    @Test
    public void givesTheEntryUrlOfTheConnectorWithTheReturnUrl() {
        configure(SAML, true);
        TestConnector saml = register(SAML, LoginEntryServiceImplTest::samlEntry);

        Optional<String> url = service.getLoginEntryUrl(SITE, SAML, request("/dx"), "/dx/sites/digitall/home.html?tab=2");

        assertEquals(Optional.of("/dx/connect.saml?siteKey=digitall&redirect=%2Fdx%2Fsites%2Fdigitall%2Fhome.html%3Ftab%3D2"), url);
        assertEquals("/dx/sites/digitall/home.html?tab=2", saml.returnUrl);
        assertEquals(SITE, saml.config.getSiteKey());
        assertEquals(SAML, saml.config.getConnectorName());
    }

    @Test
    public void givesTheEntryUrlAtTheRootContext() {
        configure(SAML, true);
        register(SAML, returnUrl -> Optional.of("/connect.saml?siteKey=digitall"));

        assertEquals(Optional.of("/connect.saml?siteKey=digitall"), service.getLoginEntryUrl(SITE, SAML, request(""), null));
    }

    @Test
    public void passesNoReturnUrlWhenThereIsNone() {
        configure(SAML, true);
        TestConnector saml = register(SAML, LoginEntryServiceImplTest::samlEntry);

        assertEquals(Optional.of("/dx/connect.saml?siteKey=digitall"), service.getLoginEntryUrl(SITE, SAML, request("/dx"), null));
        assertTrue(saml.called);
        assertNull(saml.returnUrl);
    }

    @Test
    public void dropsAReturnUrlThatLeavesTheContextOrTheOrigin() {
        configure(SAML, true);
        TestConnector saml = register(SAML, LoginEntryServiceImplTest::samlEntry);
        String[] unsafe = {"//evil.example/", "/\\evil.example", "https://evil.example/", "javascript:alert(1)",
                "/sites/digitall/home.html", "/dx/../evil", "/dx/%2e%2e/evil", "/dx/..;x/evil", "/dx/./home.html",
                "/dx/a\tb", "/dx/a b", "dx/home.html", "", "/dx/" + "a".repeat(LoginEntryServiceImpl.MAX_LENGTH)};

        for (String returnUrl : unsafe) {
            saml.returnUrl = "not called";
            Optional<String> url = service.getLoginEntryUrl(SITE, SAML, request("/dx"), returnUrl);

            assertNull("The connector received " + returnUrl, saml.returnUrl);
            assertEquals(Optional.of("/dx/connect.saml?siteKey=digitall"), url);
        }
    }

    @Test
    public void refusesAnEntryUrlThatLeavesTheContextOrTheOrigin() {
        configure(SAML, true);
        String[] unsafe = {"https://idp.example/login", "//idp.example/login", "/\\idp.example", "/connect.saml",
                "/dx/../connect.saml", "/dx/%2E%2E/connect.saml", "/dx/connect saml", "dx/connect.saml"};

        for (String entryUrl : unsafe) {
            register(SAML, returnUrl -> Optional.of(entryUrl));

            assertFalse("Accepted " + entryUrl, service.getLoginEntryUrl(SITE, SAML, request("/dx"), null).isPresent());
        }
    }

    @Test
    public void givesNoEntryUrlForAConnectorThatIsDisabledUnknownOrNotStarted() {
        configure(SAML, false);
        configure(OIDC, true);
        TestConnector saml = register(SAML, LoginEntryServiceImplTest::samlEntry);

        assertFalse(service.getLoginEntryUrl(SITE, SAML, request("/dx"), null).isPresent());
        assertFalse(service.getLoginEntryUrl(SITE, OIDC, request("/dx"), null).isPresent());
        assertFalse(service.getLoginEntryUrl(SITE, "Unknown", request("/dx"), null).isPresent());
        assertFalse(service.getLoginEntryUrl("other", SAML, request("/dx"), null).isPresent());
        assertFalse(service.getLoginEntryUrl(null, SAML, request("/dx"), null).isPresent());
        assertFalse(saml.called);
    }

    @Test
    public void givesNoEntryUrlForAConnectorThatKeepsTheDefault() {
        configure(OIDC, true);
        ConnectorService connector = new ConnectorService() {
            @Override
            public List<ConnectorPropertyInfo> getAvailableProperties() {
                return Collections.emptyList();
            }

            @Override
            public void validateSettings(ConnectorConfig settings) {
                // nothing to validate
            }
        };
        service.bindConnectorService(connector, properties(OIDC));

        assertEquals(List.of(OIDC), service.getEnabledConnectors(SITE));
        assertFalse(service.getLoginEntryUrl(SITE, OIDC, request("/dx"), null).isPresent());
    }

    @Test
    public void givesNoEntryUrlWhenTheConnectorFailsOrAnswersNull() {
        configure(SAML, true);
        register(SAML, returnUrl -> {
            throw new IllegalStateException("broken connector");
        });
        assertFalse(service.getLoginEntryUrl(SITE, SAML, request("/dx"), null).isPresent());

        register(SAML, returnUrl -> null);
        assertFalse(service.getLoginEntryUrl(SITE, SAML, request("/dx"), null).isPresent());
    }

    @Test
    public void acceptsAPathUnderTheContextWithAQueryAndAFragment() {
        assertTrue(LoginEntryServiceImpl.isPathUnderContext("/dx/sites/digitall/home.html?a=1&b=%2F#top", "/dx"));
        assertTrue(LoginEntryServiceImpl.isPathUnderContext("/dx/", "/dx"));
        assertTrue(LoginEntryServiceImpl.isPathUnderContext("/home.html", ""));
        assertFalse(LoginEntryServiceImpl.isPathUnderContext("/dx", "/dx"));
        assertFalse(LoginEntryServiceImpl.isPathUnderContext("/dxother/home.html", "/dx"));
        assertFalse(LoginEntryServiceImpl.isPathUnderContext(null, "/dx"));
    }

    private void configure(String connector, boolean enabled) {
        settings.site(SITE).getValues(connector).setProperty(JahiaAuthConstants.PROPERTY_IS_ENABLED, enabled);
    }

    private TestConnector register(String name, Function<String, Optional<String>> answer) {
        TestConnector connector = new TestConnector(answer);
        service.bindConnectorService(connector, properties(name));
        return connector;
    }

    private static Map<String, Object> properties(String name) {
        return Map.of(JahiaAuthConstants.CONNECTOR_SERVICE_NAME, name);
    }

    private static Optional<String> samlEntry(String returnUrl) {
        String redirect = returnUrl == null ? "" : "&redirect=" + URLEncoder.encode(returnUrl, StandardCharsets.UTF_8);
        return Optional.of("/dx/connect.saml?siteKey=" + SITE + redirect);
    }

    private static HttpServletRequest request(String contextPath) {
        return (HttpServletRequest) Proxy.newProxyInstance(LoginEntryServiceImplTest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class}, (proxy, method, args) -> {
                    if ("getContextPath".equals(method.getName())) {
                        return contextPath;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private static class TestConnector implements ConnectorService {
        private final Function<String, Optional<String>> answer;
        private boolean called;
        private String returnUrl;
        private ConnectorConfig config;

        TestConnector(Function<String, Optional<String>> answer) {
            this.answer = answer;
        }

        @Override
        public List<ConnectorPropertyInfo> getAvailableProperties() {
            return Collections.emptyList();
        }

        @Override
        public void validateSettings(ConnectorConfig settings) {
            // nothing to validate
        }

        @Override
        public Optional<String> getLoginEntryUrl(ConnectorConfig config, HttpServletRequest request, String returnUrl) {
            this.called = true;
            this.config = config;
            this.returnUrl = returnUrl;
            return answer.apply(returnUrl);
        }
    }

    private static final class FakeSettingsService implements SettingsService {
        private final Map<String, Settings> sites = new HashMap<>();

        Settings site(String siteKey) {
            return sites.computeIfAbsent(siteKey, key -> {
                Settings created = new Settings();
                created.setSiteKey(key);
                return created;
            });
        }

        @Override
        public Settings getSettings(String siteKey) {
            return site(siteKey);
        }

        @Override
        public void storeSettings(Settings settings) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ConnectorConfig getConnectorConfig(String siteKey, String connectorName) {
            Settings siteSettings = site(siteKey);
            return siteSettings.getValues(connectorName).isEmpty() ? null : new ConnectorConfig(siteSettings, connectorName);
        }
    }
}
