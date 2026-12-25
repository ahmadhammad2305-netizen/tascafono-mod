package it.tascafono.ponte;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/** Guarda il primo byte: se e' un telefono lo passa al ponte, altrimenti si toglie e lascia fare a Minecraft. */
final class Smistatore extends ChannelInboundHandlerAdapter {
    private final Ponte ponte;

    Smistatore(Ponte ponte) {
        this.ponte = ponte;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        ChannelPipeline p = ctx.pipeline();
        if (!(msg instanceof ByteBuf b) || !b.isReadable() || b.getByte(b.readerIndex()) != 0) {
            ctx.fireChannelRead(msg);
            p.remove(this);
            return;
        }
        for (String nome : new ArrayList<>(p.toMap().keySet())) p.remove(nome);
        Channel canale = ctx.channel();
        Tubo tubo = new Tubo();
        p.addLast("tascafono", tubo);
        tubo.aggiungi(b);
        String ip = canale.remoteAddress() instanceof InetSocketAddress a && a.getAddress() != null ? a.getAddress().getHostAddress() : "?";
        Thread.ofVirtual().name("tascafono").start(() -> ponte.servi(tubo.ingresso, new Uscita(canale), ip, canale::close));
    }

    private static final class Tubo extends ChannelInboundHandlerAdapter {
        private static final byte[] FINE = new byte[0];
        final BlockingQueue<byte[]> coda = new ArrayBlockingQueue<>(512);
        volatile boolean chiuso;
        final InputStream ingresso = new InputStream() {
            private byte[] ora = FINE;
            private int pos;

            private boolean riempi() throws IOException {
                while (pos >= ora.length) {
                    if (chiuso && coda.isEmpty()) return false;
                    try {
                        ora = coda.poll(45, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        throw new IOException(e);
                    }
                    pos = 0;
                    if (ora == null) {
                        ora = FINE;
                        throw new IOException("telefono muto");
                    }
                }
                return true;
            }

            @Override
            public int read() throws IOException {
                return riempi() ? ora[pos++] & 255 : -1;
            }

            @Override
            public int read(byte[] b, int da, int n) throws IOException {
                if (n == 0) return 0;
                if (!riempi()) return -1;
                int k = Math.min(n, ora.length - pos);
                System.arraycopy(ora, pos, b, da, k);
                pos += k;
                return k;
            }

            @Override
            public int available() {
                return ora.length - pos;
            }
        };

        boolean aggiungi(ByteBuf b) {
            try {
                byte[] x = new byte[b.readableBytes()];
                b.readBytes(x);
                return x.length == 0 || coda.offer(x);
            } finally {
                b.release();
            }
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (msg instanceof ByteBuf b && !aggiungi(b)) ctx.close();
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            chiuso = true;
            coda.offer(FINE);
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable e) {
            ctx.close();
        }
    }

    private static final class Uscita extends OutputStream {
        private final Channel canale;

        Uscita(Channel canale) {
            this.canale = canale;
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int da, int n) throws IOException {
            try {
                if (!canale.writeAndFlush(Unpooled.copiedBuffer(b, da, n)).await(10, TimeUnit.SECONDS) || !canale.isActive()) {
                    throw new IOException("telefono scollegato");
                }
            } catch (InterruptedException e) {
                throw new IOException(e);
            }
        }
    }
}
