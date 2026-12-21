package org.jahia.modules.jahiaauth.service;

import javax.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Optional;

/**
 * The login entry URLs of the connectors of a site: where to send a guest so that a connector starts its login.
 * <p>
 * A module that chooses the login page of a site, such as login-and-error-pages, lists the connectors with
 * {@link #getEnabledConnectors(String)} and asks one for its URL with {@link #getLoginEntryUrl}. This service
 * asks the connector through {@link ConnectorService#getLoginEntryUrl}, and keeps both URLs on this server under
 * the context path.
 *
 * @since 2.2.0
 */
public interface LoginEntryService {

    /**
     * The connectors that are enabled on the site and whose module is started, sorted by name. A connector of
     * this list may still give no login entry URL.
     *
     * @param siteKey the key of the site
     * @return the connector names, such as {@code [OidcConnector, Saml]}, or an empty list
     */
    List<String> getEnabledConnectors(String siteKey);

    /**
     * The URL that starts the login of the connector on the site.
     * <p>
     * A return URL that is not a path on this server under the context path is dropped, and the connector
     * receives {@code null}. An entry URL that is not such a path is refused, and logged.
     *
     * @param siteKey       the key of the site
     * @param connectorName the connector, as {@link #getEnabledConnectors(String)} names it
     * @param request       the current request, never {@code null}
     * @param returnUrl     where to send the user after the login, a path that starts with the context path, or
     *                      {@code null}
     * @return the entry URL, or empty when the connector is not enabled on the site, its module is not started,
     * or it gives no valid entry URL
     */
    Optional<String> getLoginEntryUrl(String siteKey, String connectorName, HttpServletRequest request,
            String returnUrl);
}
