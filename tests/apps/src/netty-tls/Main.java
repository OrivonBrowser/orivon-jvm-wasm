import io.netty.bootstrap.*;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.*;
import io.netty.handler.ssl.*;
import io.netty.handler.ssl.util.*;
import io.netty.handler.codec.LineBasedFrameDecoder;
import io.netty.handler.codec.string.*;
import java.util.concurrent.*;
public class Main {
    public static void main(String[] args) throws Exception {
        var cert = new SelfSignedCertificate("localhost");
        var sc = SslContextBuilder.forServer(cert.certificate(), cert.privateKey()).sslProvider(SslProvider.JDK).build();
        var cc = SslContextBuilder.forClient().sslProvider(SslProvider.JDK).trustManager(InsecureTrustManagerFactory.INSTANCE).build();
        var g = new NioEventLoopGroup(2);
        var server = new ServerBootstrap().group(g).channel(NioServerSocketChannel.class).childHandler(new ChannelInitializer<SocketChannel>() {
            protected void initChannel(SocketChannel c) { c.pipeline().addLast(sc.newHandler(c.alloc()), new LineBasedFrameDecoder(1 << 20), new StringDecoder(), new StringEncoder(), new SimpleChannelInboundHandler<String>() { protected void channelRead0(ChannelHandlerContext x, String s) { x.writeAndFlush("echo " + s + "\n"); } }); }
        }).bind("127.0.0.1", 0).sync().channel();
        var got = new CompletableFuture<String>(); int[] n = {0};
        var client = new Bootstrap().group(g).channel(NioSocketChannel.class).handler(new ChannelInitializer<SocketChannel>() {
            protected void initChannel(SocketChannel c) { c.pipeline().addLast(cc.newHandler(c.alloc(), "localhost", 1), new LineBasedFrameDecoder(1 << 20), new StringDecoder(), new StringEncoder(), new SimpleChannelInboundHandler<String>() { protected void channelRead0(ChannelHandlerContext x, String s) { if (++n[0] == 2000) got.complete(s); } }); }
        }).connect("127.0.0.1", ((java.net.InetSocketAddress) server.localAddress()).getPort()).sync().channel();
        for (int i = 0; i < 2000; i++) client.write("line " + i + " " + "x".repeat(200) + "\n");
        client.flush();
        System.out.println(got.get(60, TimeUnit.SECONDS).substring(0, 20));
        System.out.println(client.pipeline().get(SslHandler.class).engine().getSession().getProtocol());
        client.close().sync(); server.close().sync(); g.shutdownGracefully(0, 1, TimeUnit.SECONDS).sync();
    }
}
