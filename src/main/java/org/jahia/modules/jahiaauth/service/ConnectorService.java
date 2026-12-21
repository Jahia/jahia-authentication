/*
 * ==========================================================================================
 * =                   JAHIA'S DUAL LICENSING - IMPORTANT INFORMATION                       =
 * ==========================================================================================
 *
 *                                 http://www.jahia.com
 *
 *     Copyright (C) 2002-2020 Jahia Solutions Group SA. All rights reserved.
 *
 *     THIS FILE IS AVAILABLE UNDER TWO DIFFERENT LICENSES:
 *     1/GPL OR 2/JSEL
 *
 *     1/ GPL
 *     ==================================================================================
 *
 *     IF YOU DECIDE TO CHOOSE THE GPL LICENSE, YOU MUST COMPLY WITH THE FOLLOWING TERMS:
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program. If not, see <http://www.gnu.org/licenses/>.
 *
 *
 *     2/ JSEL - Commercial and Supported Versions of the program
 *     ===================================================================================
 *
 *     IF YOU DECIDE TO CHOOSE THE JSEL LICENSE, YOU MUST COMPLY WITH THE FOLLOWING TERMS:
 *
 *     Alternatively, commercial and supported versions of the program - also known as
 *     Enterprise Distributions - must be used in accordance with the terms and conditions
 *     contained in a separate written agreement between you and Jahia Solutions Group SA.
 *
 *     If you are unsure which license is appropriate for your use,
 *     please contact the sales department at sales@jahia.com.
 */
package org.jahia.modules.jahiaauth.service;

import javax.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Service to be implemented by a connector to allow Jahia OAuth to work
 *
 * @author dgaillard
 */
public interface ConnectorService {
    /**
     * This method get the list of available properties with this connector
     *
     * @return List the list of available properties
     */
    List<ConnectorPropertyInfo> getAvailableProperties();

    void validateSettings(ConnectorConfig settings) throws IOException;

    /**
     * Gives the URL that starts the login of this connector on one site, so that a guest can be sent straight to
     * it instead of the Jahia login page.
     * <p>
     * The URL is a path on this server that starts with the context path of the request, such as
     * {@code /dx/connect.saml?siteKey=digitall&redirect=%2Fdx%2Fsites%2Fdigitall%2Fhome.html}. The login starts
     * when the browser opens that URL, never in this method: Jahia may call it while a page renders, so it only
     * builds a string. It must not create or change the session, write to the response or call the identity
     * provider. A connector puts the return URL in the entry URL encoded as a query value, and its own endpoint
     * still checks it, because the browser can change it.
     * <p>
     * Callers go through {@link LoginEntryService}, which checks both URLs. The default gives no entry URL, so
     * a connector that does not override this method never serves as a login page.
     *
     * @param config    the settings of this connector on the site; {@link ConnectorConfig#getSiteKey()} names
     *                  the site
     * @param request   the current request, never {@code null}, to read the context path and the server name
     *                  only
     * @param returnUrl where to send the user after the login, a path on this server that starts with the
     *                  context path, or {@code null} to let the connector choose
     * @return the login entry URL, or empty when this connector has none on this site
     * @since 2.2.0
     */
    default Optional<String> getLoginEntryUrl(ConnectorConfig config, HttpServletRequest request, String returnUrl) {
        return Optional.empty();
    }
}
