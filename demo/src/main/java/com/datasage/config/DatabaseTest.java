package com.datasage.config;

import java.sql.Connection;
import java.sql.SQLException;

public class DatabaseTest {

    public static void main(String[] args) {

        try (Connection conn = Database.getConnection()) {

            System.out.println("Connection successful!");
            System.out.println("Database: " + conn.getCatalog());
            System.out.println("Connected: " + conn.isValid(5));

        } catch (SQLException e) {
            throw new RuntimeException("Database connection failed", e);
        }
    }
}
