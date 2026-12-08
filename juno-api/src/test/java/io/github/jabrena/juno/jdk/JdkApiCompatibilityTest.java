package io.github.jabrena.juno.jdk;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies that the public surface of Juno's JDK-shaped classes stays compatible with the host JDK. */
class JdkApiCompatibilityTest {
    private static final String JUNO_PACKAGE = "io.github.jabrena.juno.jdk";

    private static final ClassMapping[] JDK_CLASSES = {
        mapping("lang.Integer", "java.lang.Integer"),
        mapping("lang.System", "java.lang.System"),
        mapping("net.InetSocketAddress", "java.net.InetSocketAddress"),
        mapping("net.URI", "java.net.URI"),
        mapping("net.http.HttpClient", "java.net.http.HttpClient"),
        mapping("net.http.HttpHeaders", "java.net.http.HttpHeaders"),
        mapping("net.http.HttpRequest", "java.net.http.HttpRequest"),
        mapping("net.http.HttpResponse", "java.net.http.HttpResponse"),
        mapping("net.http.HttpTimeoutException", "java.net.http.HttpTimeoutException"),
        mapping("net.httpserver.Headers", "com.sun.net.httpserver.Headers"),
        mapping("net.httpserver.HttpContext", "com.sun.net.httpserver.HttpContext"),
        mapping("net.httpserver.HttpExchange", "com.sun.net.httpserver.HttpExchange"),
        mapping("net.httpserver.HttpHandler", "com.sun.net.httpserver.HttpHandler"),
        mapping("net.httpserver.HttpServer", "com.sun.net.httpserver.HttpServer"),
        mapping("net.httpserver.HttpsConfigurator", "com.sun.net.httpserver.HttpsConfigurator"),
        mapping("net.httpserver.HttpsServer", "com.sun.net.httpserver.HttpsServer"),
        mapping("security.GeneralSecurityException", "java.security.GeneralSecurityException"),
        mapping("security.Key", "java.security.Key"),
        mapping("security.KeyFactory", "java.security.KeyFactory"),
        mapping("security.KeyManagementException", "java.security.KeyManagementException"),
        mapping("security.KeyStore", "java.security.KeyStore"),
        mapping("security.KeyStoreException", "java.security.KeyStoreException"),
        mapping("security.NoSuchAlgorithmException", "java.security.NoSuchAlgorithmException"),
        mapping("security.PrivateKey", "java.security.PrivateKey"),
        mapping("security.SecureRandom", "java.security.SecureRandom"),
        mapping("security.cert.Certificate", "java.security.cert.Certificate"),
        mapping("security.cert.CertificateException", "java.security.cert.CertificateException"),
        mapping("security.cert.CertificateFactory", "java.security.cert.CertificateFactory"),
        mapping("security.spec.KeySpec", "java.security.spec.KeySpec"),
        mapping("security.spec.PKCS8EncodedKeySpec", "java.security.spec.PKCS8EncodedKeySpec"),
        mapping("util.Arrays", "java.util.Arrays"),
        mapping("util.Base64", "java.util.Base64"),
        mapping("util.BitSet", "java.util.BitSet"),
        mapping("util.Optional", "java.util.Optional"),
        mapping("util.OptionalLong", "java.util.OptionalLong")
    };

    /*
     * These are deliberately the only public methods that Juno adds to its JDK-shaped classes. They are either
     * board-only implementation hooks or documented zero-allocation extensions. Keep this list exact: a newly added
     * Juno method must be reviewed here instead of becoming an accidental part of the JDK-shaped API.
     */
    private static final Set<String> ALLOWED_JUNO_EXTENSIONS = Set.of(
        method("net.URI", "authorityTarget", "java.lang.String"),
        method("net.URI", "connectPort", "int"),
        method("net.URI", "isHttp", "boolean"),
        method("net.URI", "isSecure", "boolean"),
        method("net.URI", "requestTarget", "java.lang.String"),
        method("net.http.HttpRequest$Builder", "header", "java.net.http.HttpRequest$Builder", "java.lang.String",
                "[B"),
        method("net.http.HttpRequest$BodyPublisher", "bodyBytes", "[B"),
        method("net.http.HttpResponse$BodyHandler", "receivesText", "boolean"),
        method("net.http.HttpResponse$BodyHandler", "respond", "java.net.http.HttpResponse", "java.net.http.HttpClient",
                "int", "int", "java.net.URI"),
        method("net.http.HttpResponse$BodyHandler", "streams", "boolean"),
        method("security.KeyFactory", "encodedLength", "int", "java.security.PrivateKey"),
        method("security.KeyStore", "pem", "java.lang.String"),
        method("security.KeyStore", "serverCertificate", "java.lang.String"),
        method("security.KeyStore", "serverPrivateKey", "[B"),
        method("security.KeyStore", "serverPrivateKeyLength", "int"),
        method("security.cert.Certificate", "pem", "java.lang.String"),
        method("security.spec.PKCS8EncodedKeySpec", "encodedLength", "int"),
        method("util.Base64$Decoder", "decodedLength", "int"));

    @Test
    void junoJdkClassesExposeOnlyJdkMethodsOrDocumentedExtensions() {
        Set<String> extensions = new TreeSet<>();
        for (ClassMapping mapping : JDK_CLASSES) {
            assertPublicMethodsAreJdkMethods(mapping, extensions);
        }

        assertThat(extensions).containsExactlyInAnyOrderElementsOf(ALLOWED_JUNO_EXTENSIONS);
    }

    private static void assertPublicMethodsAreJdkMethods(ClassMapping mapping, Set<String> extensions) {
        Class<?> junoClass = load(mapping.junoName());
        Class<?> jdkClass = load(mapping.jdkName());
        Set<String> jdkMethods = Arrays.stream(jdkClass.getMethods())
                .filter(JdkApiCompatibilityTest::isRelevant)
                .map(JdkApiCompatibilityTest::jdkMethod)
                .collect(Collectors.toSet());

        for (Method method : junoClass.getMethods()) {
            if (!isRelevant(method) || method.getDeclaringClass() == Object.class) {
                continue;
            }
            String signature = junoMethod(mapping.junoName(), method);
            if (!jdkMethods.contains(junoMethodAsJdk(method))) {
                extensions.add(signature);
                assertThat(ALLOWED_JUNO_EXTENSIONS)
                        .as("unexpected public method %s", signature)
                        .contains(signature);
            }
        }

        for (Class<?> nested : junoClass.getClasses()) {
            if (nested.isSynthetic() || nested.getSimpleName().equals("EnumDesc")) {
                continue;
            }
            Class<?> jdkNested = load(mapping.jdkName() + "$" + nested.getSimpleName());
            assertPublicMethodsAreJdkMethods(new ClassMapping(nested.getName(), jdkNested.getName()), extensions);
        }
    }

    private static boolean isRelevant(Method method) {
        return !method.isSynthetic() && !method.isBridge();
    }

    private static String junoMethod(String className, Method method) {
        return method(className.substring(JUNO_PACKAGE.length() + 1), method.getName(), normalizedType(method.getReturnType()),
                Arrays.stream(method.getParameterTypes()).map(JdkApiCompatibilityTest::normalizedType).toArray(String[]::new));
    }

    private static String junoMethodAsJdk(Method method) {
        return method("", method.getName(), normalizedType(method.getReturnType()),
                Arrays.stream(method.getParameterTypes()).map(JdkApiCompatibilityTest::normalizedType).toArray(String[]::new));
    }

    private static String jdkMethod(Method method) {
        return method("", method.getName(), method.getReturnType().getName(),
                Arrays.stream(method.getParameterTypes()).map(Class::getName).toArray(String[]::new));
    }

    private static String method(String className, String name, String returnType, String... parameterTypes) {
        return className + "#" + name + "(" + String.join(",", parameterTypes) + "):" + returnType;
    }

    private static String normalizedType(Class<?> type) {
        return type.getName()
                .replace("io.github.jabrena.juno.javax", "javax")
                .replace("io.github.jabrena.juno.jdk.net.httpserver", "com.sun.net.httpserver")
                .replace(JUNO_PACKAGE, "java");
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new AssertionError("Missing compatibility class " + className, exception);
        }
    }

    private static ClassMapping mapping(String junoSuffix, String jdkName) {
        return new ClassMapping(JUNO_PACKAGE + "." + junoSuffix, jdkName);
    }

    private record ClassMapping(String junoName, String jdkName) {}
}
