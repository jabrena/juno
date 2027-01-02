package io.github.jabrena.juno.api.hardware.device.lidar;

import com.sun.net.httpserver.HttpExchange;
import io.github.jabrena.juno.hardware.device.lidar.RplidarA2;

import java.io.IOException;
import java.io.OutputStream;

import static java.net.HttpURLConnection.HTTP_OK;

/**
 * The two HTTP endpoints of {@link UsbHostRplidarA2Web}: {@code GET /} sends a page that draws the map in the
 * browser, and {@code GET /scan} sends the latest revolution as {@code {"rev":N,"d":[360 distances in mm]}}. The board
 * only sends numbers; the page draws the rings, the spokes, the points and the line to the nearest obstacle, and
 * scales the map to the farthest return, rounded up to a whole metre.
 *
 * <p>The JSON is written digit by digit from a buffer allocated once, so serving a scan allocates nothing.
 *
 * @since 0.3.0
 */
final class LidarWebPage {
    private static final String CONTENT_TYPE = "Content-Type";
    /** A length of 0 sends a body that ends when the connection closes. */
    private static final int UNTIL_CLOSE = 0;

    private static final String PAGE = """
            <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width">
            <title>RPLIDAR A2</title><style>body{margin:0;background:#000;color:#ccc;font:14px monospace;\
            text-align:center}canvas{width:min(100vw,92vh);height:auto}</style></head><body>
            <canvas id="c" width="600" height="600"></canvas><div id="s">connecting</div><script>
            const c=document.getElementById('c'),g=c.getContext('2d'),s=document.getElementById('s'),R=285,C=300;
            const P=(a,r)=>[C+r*Math.sin(a*Math.PI/180),C-r*Math.cos(a*Math.PI/180)];
            function draw(d){let far=0,near=0,nd=0,n=0;
            for(let i=0;i<360;i++){const v=d[i];if(v>0){n++;if(v>far)far=v;if(!near||v<near){near=v;nd=i}}}
            const max=Math.max(1000,Math.ceil(far/1000)*1000);
            g.fillStyle='#000';g.fillRect(0,0,600,600);g.strokeStyle='#555';g.lineWidth=1;
            g.fillStyle='#888';g.font='13px monospace';g.textAlign='center';
            for(let k=1;k<=3;k++){const r=R*k/3;g.beginPath();g.arc(C,C,r,0,2*Math.PI);g.stroke();
            g.fillText((max*k/3000).toFixed(1)+' m',C,C-r+14)}
            for(let a=0;a<360;a+=30){const[x,y]=P(a,R);g.beginPath();g.moveTo(C,C);g.lineTo(x,y);g.stroke()}
            g.fillStyle='#f22';
            for(let i=0;i<360;i++){if(d[i]>0){const[x,y]=P(i,d[i]*R/max);g.fillRect(x-1.5,y-1.5,3,3)}}
            if(near){const[x,y]=P(nd,near*R/max);g.strokeStyle='#fff';g.beginPath();g.moveTo(C,C);
            g.lineTo(x,y);g.stroke()}
            g.fillStyle='#0f0';g.beginPath();g.arc(C,C,4,0,2*Math.PI);g.fill();return[n,near,nd]}
            async function tick(){try{const j=await(await fetch('/scan')).json();const[n,near,nd]=draw(j.d);
            s.textContent='rev '+j.rev+'  points '+n+'  nearest '+near+' mm at '+nd+' deg'}
            catch(e){s.textContent='no data: '+e}setTimeout(tick,200)}
            tick();
            </script></body></html>
            """;

    private final LidarSnapshot snapshot;
    private final short[] distances = new short[RplidarA2.DEGREES];

    LidarWebPage(LidarSnapshot snapshot) {
        this.snapshot = snapshot;
    }

    /** {@code GET /}: the page that polls {@code /scan} and draws the map. */
    void index(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set(CONTENT_TYPE, "text/html");
        exchange.sendResponseHeaders(HTTP_OK, PAGE.length());
        try (OutputStream body = exchange.getResponseBody()) {
            for (int index = 0; index < PAGE.length(); index++) {
                body.write(PAGE.charAt(index));
            }
        }
    }

    /** {@code GET /scan}: the latest revolution as JSON. */
    void scan(HttpExchange exchange) throws IOException {
        int revolution = snapshot.copyInto(distances);
        exchange.getResponseHeaders().set(CONTENT_TYPE, "application/json");
        exchange.sendResponseHeaders(HTTP_OK, UNTIL_CLOSE);
        try (OutputStream body = exchange.getResponseBody()) {
            text(body, "{\"rev\":");
            number(body, revolution);
            text(body, ",\"d\":[");
            for (int degree = 0; degree < RplidarA2.DEGREES; degree++) {
                if (degree > 0) {
                    body.write(',');
                }
                number(body, distances[degree]);
            }
            text(body, "]}");
        }
    }

    private static void text(OutputStream body, String text) throws IOException {
        for (int index = 0; index < text.length(); index++) {
            body.write(text.charAt(index));
        }
    }

    /** Writes a non-negative {@code value} in decimal without building a String. */
    private static void number(OutputStream body, int value) throws IOException {
        int power = 1;
        while (power <= value / 10) {
            power = power * 10;
        }
        for (; power > 0; power = power / 10) {
            body.write('0' + value / power % 10);
        }
    }
}
