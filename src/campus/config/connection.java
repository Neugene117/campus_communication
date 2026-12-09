package campus.config;

import java.io.IOException;
import java.lang.reflect.*;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import java.util.concurrent.LinkedBlockingDeque;

public class connection {

    private static final int MAX_IDLE = 16;
    private static final LinkedBlockingDeque<Connection> idle = new LinkedBlockingDeque<>();
    private static volatile Properties settings;

    public static Connection connect() throws SQLException {
        Connection real;
        while ((real = idle.pollFirst()) != null) {
            if (valid(real)) return pooled(real);
            closeQuietly(real);
        }
        return pooled(open());
    }

    private static Connection open() throws SQLException {
        Properties p = settings();
        String url = p.getProperty("db.url", "jdbc:mysql://localhost:3307/campus_connect");
        String username = p.getProperty("db.user", "root");
        String password = p.getProperty("db.password", "");
        return DriverManager.getConnection(url, username, password);
    }

    private static boolean valid(Connection c) {
        try {
            return !c.isClosed() && c.isValid(2);
        }
        catch (SQLException e) {
            return false;
        }
    }

    private static void closeQuietly(Connection c) {
        try {
            c.close();
        }
        catch (SQLException ignored) {
        }
    }

    private static Connection pooled(Connection real) {
        InvocationHandler handler = new InvocationHandler() {
            private boolean closed;
            @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                switch (method.getName()) {
                    case "close" -> {
                        if (closed) return null;
                        closed = true;
                        try {
                            if (!real.getAutoCommit()) {
                                real.rollback();
                                real.setAutoCommit(true);
                            }
                            if (idle.size() < MAX_IDLE) idle.offerFirst(real);
                            else real.close();
                        }
                        catch (SQLException e) {
                            closeQuietly(real);
                        }
                        return null;
                    }
                    case "isClosed" -> {
                        return closed || real.isClosed();
                    }
                    case "toString" -> {
                        return "Pooled " + real;
                    }
                    case "hashCode" -> {
                        return System.identityHashCode(proxy);
                    }
                    case "equals" -> {
                        return proxy == args[0];
                    }
                    default -> {
                        if (closed) throw new SQLException("Connection is closed");
                        try {
                            return method.invoke(real, args);
                        }
                        catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                    }
                }
            }
        };
        return (Connection) Proxy.newProxyInstance(connection.class.getClassLoader(), new Class<?>[]{Connection.class}, handler);
    }

    private static Properties settings() throws SQLException {
        if (settings == null) {
            try {
                settings = Settings.load("server");
            }
            catch (IOException e) {
                throw new SQLException("Cannot read database settings: " + e.getMessage(), e);
            }
        }
        return settings;
    }
}
