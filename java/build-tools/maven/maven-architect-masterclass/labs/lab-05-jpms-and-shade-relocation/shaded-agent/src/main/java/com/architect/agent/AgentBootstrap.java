package com.architect.agent;

import com.architect.jpms.api.LedgerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AgentBootstrap {
    private static final Logger LOG = LoggerFactory.getLogger(AgentBootstrap.class);

    public static void main(String[] args) {
        LedgerService service = new LedgerService();
        LOG.info("Agent result: {}", service.recordEntry("ACC-100", 500L));
    }
}
