class ProviderUnavailableError(Exception):
    """The provider did not give a usable answer: no connection, timeout, error status, malformed body."""
