package lab.architecture.errors;

import java.util.List;

public class UnsupportedApiVersionException extends RuntimeException {
    final String requested;
    final List<String> supported;

    public UnsupportedApiVersionException(String requested, List<String> supported, String message) {
        super(message);
        this.requested = requested;
        this.supported = supported;
    }
}
