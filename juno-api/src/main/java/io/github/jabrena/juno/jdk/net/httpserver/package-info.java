/**
 * Board-side implementations of the JDK's {@code com.sun.net.httpserver} API: {@code HttpServer}, {@code HttpsServer}
 * and the exchange a handler answers. The compiler reads every class here under {@code com.sun.net.httpserver}. The
 * server uses a bounded set of workers and dispatches each handler on a virtual thread.
 */
@NullMarked
package io.github.jabrena.juno.jdk.net.httpserver;

import org.jspecify.annotations.NullMarked;
