package org.jahia.modules.jahiaauth.impl;

import org.jahia.modules.jahiaauth.service.ConnectorConfig;
import org.jahia.modules.jahiaauth.service.ConnectorService;
import org.jahia.modules.jahiaauth.service.JahiaAuthConstants;
import org.jahia.modules.jahiaauth.service.LoginEntryService;
import org.jahia.modules.jahiaauth.service.Settings;
import org.jahia.modules.jahiaauth.service.SettingsService;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Component(service = LoginEntryService.class, immediate = true)
public class LoginEntryServiceImpl implements LoginEntryService {
    private static final Logger logger = LoggerFactory.getLogger(LoginEntryServiceImpl.class);
    static final int MAX_LENGTH = 2048;

    private final Map<String, ConnectorService> connectors = new ConcurrentHashMap<>();
    private SettingsService settingsService;

    @Reference
    public void setSettingsService(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @Reference(service = ConnectorService.class, cardinality = ReferenceCardinality.MULTIPLE, policy = ReferencePolicy.DYNAMIC)
    public void bindConnectorService(ConnectorService connectorService, Map<String, Object> properties) {
        Object name = properties.get(JahiaAuthConstants.CONNECTOR_SERVICE_NAME);
        if (name != null) {
            connectors.put(name.toString(), connectorService);
        }
    }

    public void unbindConnectorService(ConnectorService connectorService, Map<String, Object> properties) {
        Object name = properties.get(JahiaAuthConstants.CONNECTOR_SERVICE_NAME);
        if (name != null) {
            connectors.remove(name.toString(), connectorService);
        }
    }

    @Override
    public List<String> getEnabledConnectors(String siteKey) {
        if (siteKey == null) {
            return Collections.emptyList();
        }
        Settings.Values siteValues = settingsService.getSettings(siteKey).getValues(null);
        return siteValues.getSubValueKeys().stream()
                .filter(connectors::containsKey)
                .filter(name -> Boolean.TRUE.equals(siteValues.getSubValues(name).getBooleanProperty(JahiaAuthConstants.PROPERTY_IS_ENABLED)))
                .sorted()
                .collect(Collectors.toList());
    }

    @Override
    public Optional<String> getLoginEntryUrl(String siteKey, String connectorName, HttpServletRequest request, String returnUrl) {
        ConnectorService connector = siteKey == null || connectorName == null ? null : connectors.get(connectorName);
        ConnectorConfig config = connector == null ? null : settingsService.getConnectorConfig(siteKey, connectorName);
        if (config == null || !Boolean.TRUE.equals(config.getBooleanProperty(JahiaAuthConstants.PROPERTY_IS_ENABLED))) {
            return Optional.empty();
        }
        String contextPath = Optional.ofNullable(request.getContextPath()).orElse("");
        String checkedReturnUrl = isPathUnderContext(returnUrl, contextPath) ? returnUrl : null;
        if (returnUrl != null && checkedReturnUrl == null) {
            logger.debug("Dropped a return URL that is not a path under the context path, for connector {}", connectorName);
        }
        try {
            // a connector that breaks the contract by answering null fails here like one that throws
            return connector.getLoginEntryUrl(config, request, checkedReturnUrl)
                    .filter(entryUrl -> isAcceptedEntryUrl(entryUrl, contextPath, connectorName));
        } catch (RuntimeException e) {
            logger.warn("Connector {} failed to give its login entry URL for site {}", connectorName, siteKey, e);
            return Optional.empty();
        }
    }

    private static boolean isAcceptedEntryUrl(String entryUrl, String contextPath, String connectorName) {
        if (isPathUnderContext(entryUrl, contextPath)) {
            return true;
        }
        logger.warn("Connector {} gave a login entry URL that is not a path under the context path {}, ignored", connectorName, contextPath);
        return false;
    }

    /**
     * Whether the browser opens the value as a path of this server under the context path: it starts with the
     * context path and a slash, has no scheme, no host, no backslash, no space or control character and no dot
     * segment, and has at most {@value #MAX_LENGTH} characters.
     */
    static boolean isPathUnderContext(String value, String contextPath) {
        if (value == null || value.length() > MAX_LENGTH || !value.startsWith(contextPath + "/") || value.startsWith("//")) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            // browsers drop tabs and new lines ("/\t/host" becomes "//host") and read a backslash as a slash
            if (c <= 0x20 || c == 0x7f || c == '\\') {
                return false;
            }
        }
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException e) {
            return false;
        }
        if (uri.getScheme() != null || uri.getRawAuthority() != null || uri.getRawPath() == null) {
            return false;
        }
        for (String segment : uri.getRawPath().split("/", -1)) {
            // browsers read %2e as a dot; Tomcat reads "..;x" as ".."
            String name = segment.replaceAll("(?i)%2e", ".");
            int semicolon = name.indexOf(';');
            name = semicolon < 0 ? name : name.substring(0, semicolon);
            if (".".equals(name) || "..".equals(name)) {
                return false;
            }
        }
        return true;
    }
}
