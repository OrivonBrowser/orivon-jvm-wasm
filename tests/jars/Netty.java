// needs: network
// jars: netty-common-4.1.142.Final.jar netty-buffer-4.1.142.Final.jar netty-transport-4.1.142.Final.jar netty-resolver-4.1.142.Final.jar netty-codec-4.1.142.Final.jar netty-codec-http-4.1.142.Final.jar netty-handler-4.1.142.Final.jar
// vm: -Dio.netty.noUnsafe=false
// timeout: 180
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.*;
import java.net.*;

public class Netty {
  public static void main(String[] args) throws Exception {
    EventLoopGroup boss = new NioEventLoopGroup(1), work = new NioEventLoopGroup(2);
    Channel ch = new ServerBootstrap().group(boss, work).channel(NioServerSocketChannel.class).childHandler(new ChannelInitializer<SocketChannel>() {
      protected void initChannel(SocketChannel c) {
        c.pipeline().addLast(new HttpServerCodec(), new HttpObjectAggregator(1 << 20), new SimpleChannelInboundHandler<FullHttpRequest>() {
          protected void channelRead0(ChannelHandlerContext x, FullHttpRequest q) {
            var body = Unpooled.copiedBuffer(("netty " + q.method() + " " + q.uri() + " " + q.content().readableBytes()).getBytes());
            var r = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, body); HttpUtil.setContentLength(r, body.readableBytes()); x.writeAndFlush(r);
          }
        });
      }
    }).bind("127.0.0.1", 0).sync().channel();
    int port = ((InetSocketAddress) ch.localAddress()).getPort();
    for (int i = 0; i < 20; i++) {
      HttpURLConnection c = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + "/" + i).toURL().openConnection(Proxy.NO_PROXY);
      if (i % 2 == 1) { c.setDoOutput(true); c.getOutputStream().write(new byte[i * 1000]); }
      System.out.println(new String(c.getInputStream().readAllBytes()));
    }
    ch.close().sync(); boss.shutdownGracefully().sync(); work.shutdownGracefully().sync(); System.out.println("closed");
  }
}
