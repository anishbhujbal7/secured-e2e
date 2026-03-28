package com.example.client.db;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class HistoryService {

    private final DatabaseManager databaseManager;
    private final DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("HH:mm");

    public void saveMessage(String peerId, String text, boolean isMe) {
        String sql = "INSERT INTO chat_history (peer_id, message_text, is_me, timestamp) VALUES (?, ?, ?, CURRENT_TIMESTAMP)";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, peerId);
            pstmt.setString(2, text);
            pstmt.setInt(3, isMe ? 1 : 0);
            pstmt.executeUpdate();
            log.debug("Message saved to history for peer: {}", peerId);
        } catch (SQLException e) {
            log.error("Failed to save message to history", e);
        }
    }

    public List<Map<String, Object>> getHistory(String peerId) {
        List<Map<String, Object>> history = new ArrayList<>();
        String sql = "SELECT message_text, is_me, timestamp FROM chat_history WHERE peer_id = ? ORDER BY timestamp ASC";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, peerId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> msg = new HashMap<>();
                    msg.put("messageText", rs.getString("message_text"));
                    msg.put("isOutgoing", rs.getInt("is_me") == 1);
                    // Convert SQL timestamp to epoch millis for JS
                    java.sql.Timestamp ts = rs.getTimestamp("timestamp");
                    if (ts != null) {
                        msg.put("timestamp", ts.getTime());
                    } else {
                        msg.put("timestamp", System.currentTimeMillis());
                    }
                    history.add(msg);
                }
            }
        } catch (SQLException e) {
            log.error("Failed to fetch history for peer: {}", peerId, e);
        }
        return history;
    }
}
