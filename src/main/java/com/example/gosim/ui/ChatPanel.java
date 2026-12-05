package com.example.gosim.ui;

import com.example.gosim.net.ChatText;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.function.Consumer;

import static com.example.gosim.i18n.I18n.t;

/**
 * 联机房间里的聊天框：消息记录 + 一行输入。
 * <p>只负责显示与收集输入，发不发得出去由调用方决定（{@code room.sendChat}）。
 * 自己发的消息也由服务端回显后走同一条追加路径，所以这里不做本地预显示——
 * 否则一旦回显失败，界面会留下一条对方根本没看到的“幽灵消息”。</p>
 */
public final class ChatPanel extends JPanel {

    private static final Color BG = new Color(30, 20, 12, 236);
    private static final Color GOLD = new Color(186, 140, 74);
    private static final Color CREAM = new Color(244, 228, 199);
    private static final Color DIM = new Color(176, 158, 132);
    private static final Color MINE = new Color(168, 200, 160);

    private final Consumer<String> onSend;
    private final JTextPane log = new JTextPane();
    private final JTextField input = new JTextField();
    private final JButton sendButton;
    private final SimpleAttributeSet nameStyle = new SimpleAttributeSet();
    private final SimpleAttributeSet mineStyle = new SimpleAttributeSet();
    private final SimpleAttributeSet textStyle = new SimpleAttributeSet();
    private final SimpleAttributeSet systemStyle = new SimpleAttributeSet();

    public ChatPanel(Consumer<String> onSend) {
        this.onSend = onSend;
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        setAlignmentX(LEFT_ALIGNMENT);

        JLabel title = new JLabel(t("room.chat"));
        title.setFont(Skin.font(Font.BOLD, 13));
        title.setForeground(CREAM);
        title.setAlignmentX(LEFT_ALIGNMENT);
        add(title);
        add(Box.createVerticalStrut(6));

        log.setEditable(false);
        log.setOpaque(false);
        log.setForeground(CREAM);
        log.setFont(Skin.font(Font.PLAIN, 12));
        log.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
        log.setFocusable(true);
        log.getAccessibleContext().setAccessibleName(t("room.chat"));
        log.getAccessibleContext().setAccessibleDescription(t("room.chatDesc"));

        JScrollPane scroll = new JScrollPane(log);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        scroll.setPreferredSize(new Dimension(300, 96));
        scroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 96));
        scroll.setAlignmentX(LEFT_ALIGNMENT);
        add(scroll);
        add(Box.createVerticalStrut(6));

        input.setFont(Skin.font(Font.PLAIN, 12));
        input.setToolTipText(t("room.chatHint"));
        input.getAccessibleContext().setAccessibleName(t("room.chatInput"));
        limitLength(input);
        input.addActionListener(e -> submit());

        sendButton = new JButton(t("room.chatSend"));
        sendButton.setFont(Skin.font(Font.PLAIN, 11));
        sendButton.setForeground(new Color(44, 28, 14));
        sendButton.setBackground(new Color(214, 176, 104));
        sendButton.setFocusPainted(false);
        sendButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        sendButton.setMargin(new java.awt.Insets(2, 10, 2, 10));
        sendButton.addActionListener(e -> submit());

        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setOpaque(false);
        row.add(input, BorderLayout.CENTER);
        row.add(sendButton, BorderLayout.EAST);
        row.setAlignmentX(LEFT_ALIGNMENT);
        add(row);

        buildStyles();
        appendSystem(t("room.chatWelcome"));
    }

    private void buildStyles() {
        StyleConstants.setBold(nameStyle, true);
        StyleConstants.setForeground(nameStyle, new Color(226, 190, 126));
        StyleConstants.setBold(mineStyle, true);
        StyleConstants.setForeground(mineStyle, MINE);
        StyleConstants.setForeground(textStyle, CREAM);
        StyleConstants.setItalic(systemStyle, true);
        StyleConstants.setForeground(systemStyle, DIM);
    }

    /** 输入框硬性截断，避免用户敲完 500 字才发现被服务端截掉。 */
    private static void limitLength(JTextField field) {
        if (!(field.getDocument() instanceof AbstractDocument doc)) {
            return;
        }
        doc.setDocumentFilter(new DocumentFilter() {
            @Override
            public void insertString(FilterBypass fb, int offset, String text, AttributeSet attr)
                    throws BadLocationException {
                replace(fb, offset, 0, text, attr);
            }

            @Override
            public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attr)
                    throws BadLocationException {
                int existing = fb.getDocument().getLength() - length;
                int room = ChatText.MAX_LENGTH - existing;
                if (room <= 0) {
                    return;
                }
                String clipped = text != null && text.length() > room ? text.substring(0, room) : text;
                super.replace(fb, offset, length, clipped, attr);
            }
        });
    }

    /** 追加一条聊天；mine 为 true 时名字用绿色，方便一眼看出哪些是自己说的。 */
    public void append(String name, String text, boolean mine) {
        String clean = ChatText.sanitize(text);
        if (clean.isEmpty()) {
            return;
        }
        StyledDocument doc = log.getStyledDocument();
        try {
            if (doc.getLength() > 0) {
                doc.insertString(doc.getLength(), "\n", null);
            }
            doc.insertString(doc.getLength(),
                    (name == null || name.isBlank() ? "?" : name) + t("room.chatNameSep"),
                    mine ? mineStyle : nameStyle);
            doc.insertString(doc.getLength(), clean, textStyle);
        } catch (BadLocationException ignored) {
            // 文档长度只会增长，正常不会越界
        }
        trimHistory();
        log.setCaretPosition(doc.getLength());
    }

    /** 系统提示：加入/离开/连接断开等。 */
    public void appendSystem(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        StyledDocument doc = log.getStyledDocument();
        try {
            if (doc.getLength() > 0) {
                doc.insertString(doc.getLength(), "\n", null);
            }
            doc.insertString(doc.getLength(), text, systemStyle);
        } catch (BadLocationException ignored) {
            // 同上
        }
        trimHistory();
        log.setCaretPosition(doc.getLength());
    }

    /** 只保留最近的一段：房间开久了也不至于把内存越堆越大。 */
    private void trimHistory() {
        StyledDocument doc = log.getStyledDocument();
        int max = 6000;
        if (doc.getLength() <= max) {
            return;
        }
        try {
            String tail = doc.getText(doc.getLength() - max / 2, max / 2);
            int newline = tail.indexOf('\n');
            String keep = newline >= 0 ? tail.substring(newline + 1) : tail;
            doc.remove(0, doc.getLength());
            doc.insertString(0, keep, textStyle);
        } catch (BadLocationException ignored) {
            // 截断失败就保持原样，不影响继续聊天
        }
    }

    /** 清空记录并恢复欢迎语（换房间时调用）。 */
    public void clear() {
        log.setText("");
        appendSystem(t("room.chatWelcome"));
        input.setText("");
        setInputEnabled(true);
    }

    /** 输入是否可用；连接断开后关掉，避免用户对着空气说话。 */
    public void setInputEnabled(boolean enabled) {
        input.setEnabled(enabled);
        sendButton.setEnabled(enabled);
        input.setToolTipText(enabled ? t("room.chatHint") : t("room.chatClosed"));
    }

    private void submit() {
        if (!input.isEnabled()) {
            return;     // 连接已断，别把消息丢进黑洞
        }
        String text = ChatText.sanitize(input.getText());
        if (text.isEmpty() || onSend == null) {
            return;
        }
        input.setText("");
        input.requestFocusInWindow();
        onSend.accept(text);
    }

    /** 测试用：直接投递一段文本（等价于输入后回车）。 */
    void sendForTest(String text) {
        input.setText(text);
        submit();
    }

    /** 测试用：当前记录。 */
    String logText() {
        return log.getText();
    }

    /** 测试用：输入框内容。 */
    String inputText() {
        return input.getText();
    }

    /** 测试用：输入是否可用。 */
    boolean inputEnabled() {
        return input.isEnabled();
    }

    @Override
    public Dimension getPreferredSize() {
        Dimension size = super.getPreferredSize();
        return new Dimension(Math.min(size.width, 340), Math.min(size.height, 190));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(BG);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 12, 12));
            g2.setColor(GOLD);
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 2, getHeight() - 2, 12, 12));
        } finally {
            g2.dispose();
        }
        super.paintComponent(g);
    }
}
