package by.bankagent.platform.http;

import java.io.IOException;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.util.Map;

import by.bankagent.platform.error.ApiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.StreamingHttpOutputMessage;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Turns a call that got no HTTP response into an {@link ApiException}: a timeout and any other I/O
 * failure get their own codes. Done at the request factory level, not in an interceptor, to keep
 * request bodies streamed.
 */
final class FailureTranslatingRequestFactory implements ClientHttpRequestFactory {

    private final ClientHttpRequestFactory delegate;
    private final TransportErrorCodes codes;

    FailureTranslatingRequestFactory(ClientHttpRequestFactory delegate, TransportErrorCodes codes) {
        this.delegate = delegate;
        this.codes = codes;
    }

    @Override
    public ClientHttpRequest createRequest(URI uri, HttpMethod httpMethod) throws IOException {
        return new TranslatingRequest(delegate.createRequest(uri, httpMethod));
    }

    private final class TranslatingRequest implements ClientHttpRequest, StreamingHttpOutputMessage {

        private final ClientHttpRequest request;

        private TranslatingRequest(ClientHttpRequest request) {
            this.request = request;
        }

        @Override
        public ClientHttpResponse execute() {
            try {
                return request.execute();
            } catch (HttpTimeoutException | SocketTimeoutException timeout) {
                throw new ApiException(codes.timeout(), timeout);
            } catch (IOException failure) {
                throw new ApiException(codes.unavailable(), failure);
            }
        }

        @Override
        public void setBody(Body body) {
            if (request instanceof StreamingHttpOutputMessage streaming) {
                streaming.setBody(body);
            } else {
                writeBuffered(body);
            }
        }

        private void writeBuffered(Body body) {
            try {
                body.writeTo(request.getBody());
            } catch (IOException failure) {
                throw new ApiException(codes.unavailable(), failure);
            }
        }

        @Override
        public OutputStream getBody() throws IOException {
            return request.getBody();
        }

        @Override
        public HttpHeaders getHeaders() {
            return request.getHeaders();
        }

        @Override
        public HttpMethod getMethod() {
            return request.getMethod();
        }

        @Override
        public URI getURI() {
            return request.getURI();
        }

        @Override
        public Map<String, Object> getAttributes() {
            return request.getAttributes();
        }
    }
}
