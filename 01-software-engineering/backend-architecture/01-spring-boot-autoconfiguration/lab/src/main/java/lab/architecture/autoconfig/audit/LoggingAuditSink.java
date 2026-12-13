package lab.architecture.autoconfig.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Sink mặc định: ghi ra log. */
public class LoggingAuditSink implements AuditSink {
    private static final Logger LOG = LoggerFactory.getLogger("AUDIT");

    @Override
    public void write(String line) {
        LOG.info(line);
    }
}
