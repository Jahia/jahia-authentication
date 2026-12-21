package org.jahia.modules.jahiaauth.service;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertFalse;

public class ConnectorServiceTest {

    @Test
    public void aConnectorThatDoesNotOverrideTheMethodGivesNoLoginEntryUrl() {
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

        assertFalse(connector.getLoginEntryUrl(null, null, "/sites/digitall/home.html").isPresent());
    }
}
