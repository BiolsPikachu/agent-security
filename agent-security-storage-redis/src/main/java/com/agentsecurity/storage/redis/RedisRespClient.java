package com.agentsecurity.storage.redis;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class RedisRespClient {

    private final RedisConnectionConfig config;

    public RedisRespClient(RedisConnectionConfig config) {
        this.config = config;
    }

    public Object execute(String... command) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(config.host(), config.port()), config.timeoutMillis());
            socket.setSoTimeout(config.timeoutMillis());

            OutputStream outputStream = new BufferedOutputStream(socket.getOutputStream());
            InputStream inputStream = new BufferedInputStream(socket.getInputStream());

            if (!config.password().isBlank()) {
                sendCommand(outputStream, "AUTH", config.password());
                parseResponse(inputStream);
            }
            if (config.database() > 0) {
                sendCommand(outputStream, "SELECT", String.valueOf(config.database()));
                parseResponse(inputStream);
            }

            sendCommand(outputStream, command);
            return parseResponse(inputStream);
        } catch (IOException exception) {
            throw new RuntimeException("redis command failed", exception);
        }
    }

    public boolean setNxPx(String key, String value, long ttlMillis) {
        Object response = execute("SET", key, value, "NX", "PX", String.valueOf(Math.max(1L, ttlMillis)));
        return "OK".equals(response);
    }

    public boolean set(String key, String value) {
        Object response = execute("SET", key, value);
        return "OK".equals(response);
    }

    public String getString(String key) {
        Object response = execute("GET", key);
        return response == null ? null : response.toString();
    }

    public long del(String key) {
        Object response = execute("DEL", key);
        return response instanceof Number number ? number.longValue() : 0L;
    }

    public long rpush(String key, String value) {
        Object response = execute("RPUSH", key, value);
        return response instanceof Number number ? number.longValue() : 0L;
    }

    public boolean ltrim(String key, long start, long stop) {
        Object response = execute("LTRIM", key, String.valueOf(start), String.valueOf(stop));
        return "OK".equals(response);
    }

    public List<String> lrangeStrings(String key, long start, long stop) {
        Object response = execute("LRANGE", key, String.valueOf(start), String.valueOf(stop));
        if (!(response instanceof List<?> list)) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (Object item : list) {
            if (item != null) {
                values.add(item.toString());
            }
        }
        return values;
    }

    public long sadd(String key, String value) {
        Object response = execute("SADD", key, value);
        return response instanceof Number number ? number.longValue() : 0L;
    }

    public long srem(String key, String value) {
        Object response = execute("SREM", key, value);
        return response instanceof Number number ? number.longValue() : 0L;
    }

    public Set<String> smembers(String key) {
        Object response = execute("SMEMBERS", key);
        if (!(response instanceof List<?> list)) {
            return Set.of();
        }
        Set<String> values = new LinkedHashSet<>();
        for (Object item : list) {
            if (item != null) {
                values.add(item.toString());
            }
        }
        return values;
    }

    public boolean expireSeconds(String key, long ttlSeconds) {
        Object response = execute("EXPIRE", key, String.valueOf(Math.max(1L, ttlSeconds)));
        return response instanceof Number number && number.longValue() == 1L;
    }

    private void sendCommand(OutputStream outputStream, String... command) throws IOException {
        outputStream.write(('*' + String.valueOf(command.length) + "\r\n").getBytes(StandardCharsets.UTF_8));
        for (String argument : command) {
            byte[] argBytes = (argument == null ? "" : argument).getBytes(StandardCharsets.UTF_8);
            outputStream.write(('$' + String.valueOf(argBytes.length) + "\r\n").getBytes(StandardCharsets.UTF_8));
            outputStream.write(argBytes);
            outputStream.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        outputStream.flush();
    }

    private Object parseResponse(InputStream inputStream) throws IOException {
        int prefix = inputStream.read();
        if (prefix == -1) {
            throw new EOFException("empty redis response");
        }
        return switch ((char) prefix) {
            case '+' -> readLine(inputStream);
            case '-' -> throw new IOException("redis error: " + readLine(inputStream));
            case ':' -> Long.parseLong(readLine(inputStream));
            case '$' -> parseBulkString(inputStream);
            case '*' -> parseArray(inputStream);
            default -> throw new IOException("unsupported redis response prefix: " + (char) prefix);
        };
    }

    private Object parseBulkString(InputStream inputStream) throws IOException {
        int length = Integer.parseInt(readLine(inputStream));
        if (length < 0) {
            return null;
        }

        byte[] data = inputStream.readNBytes(length);
        if (data.length != length) {
            throw new EOFException("incomplete bulk string response");
        }
        expectCrLf(inputStream);
        return new String(data, StandardCharsets.UTF_8);
    }

    private List<Object> parseArray(InputStream inputStream) throws IOException {
        int count = Integer.parseInt(readLine(inputStream));
        if (count < 0) {
            return List.of();
        }

        List<Object> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            result.add(parseResponse(inputStream));
        }
        return result;
    }

    private String readLine(InputStream inputStream) throws IOException {
        StringBuilder builder = new StringBuilder();
        while (true) {
            int value = inputStream.read();
            if (value == -1) {
                throw new EOFException("unexpected EOF while reading redis response line");
            }
            if (value == '\r') {
                int next = inputStream.read();
                if (next != '\n') {
                    throw new IOException("invalid redis response line ending");
                }
                return builder.toString();
            }
            builder.append((char) value);
        }
    }

    private void expectCrLf(InputStream inputStream) throws IOException {
        int first = inputStream.read();
        int second = inputStream.read();
        if (first != '\r' || second != '\n') {
            throw new IOException("invalid redis bulk string ending");
        }
    }
}
