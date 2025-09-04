package val;

import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.Psapi;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.Memory;
import net.sourceforge.tess4j.TesseractException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.sourceforge.tess4j.Tesseract;
import org.apache.commons.text.similarity.LevenshteinDistance;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import javax.swing.border.EmptyBorder;
import java.awt.AWTException;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.image.BufferedImage;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.swing.table.DefaultTableCellRenderer;
import java.util.prefs.Preferences;
import java.util.Map;

public class Main {

    // "VALORANT-Win64-Shipping.exe" "无畏契约登录器.exe"
    private static final String TARGET_PROCESS_NAME = "VALORANT-Win64-Shipping.exe";
    private static final Rectangle CHAT_AREA = new Rectangle(30, 970, 440, 60);
    private static final String PREF_KEY_GAS_URL = "gasWebAppUrl";
    private static final Logger LOGGER = LoggerFactory.getLogger(Main.class);
    private volatile boolean isRunning = false;
    private Thread monitoringThread;
    private ResultsFrame resultsFrame;
    private String candidateText = "";
    private int candidateCount = 0;
    private String lastLoggedText = "";
    private boolean wasTargetProcessActive = false;

    // OCR 인식률
    private static final int REPEAT_TIME = 400;
    private static final int CONFIRMATION_THRESHOLD = 2; // n번 연속으로 감지되어야함
    private static final double SIMILARITY_THRESHOLD = 0.40; // n% 이상 유사 감지

    private static final Map<String, String> LANG_MAP = Map.of( // For OCR

            "English", "eng",
            "Korean", "kor",
            "Chinese Simplified", "chi_sim",
            "Chinese Traditional", "chi_tra",
            "Japanese", "jpn"

    );

    private static final Map<String, String> TRANSLATOR_LANG_MAP = Map.of( // For 번역

            "English", "en",
            "Korean", "ko",
            "Chinese Simplified", "zh-CN",
            "Chinese Traditional", "zh-TW",
            "Japanese", "ja"

    );

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            Main mainApp = new Main();
            mainApp.setGUI();

        });

    }

    private void setGUI() {

        JFrame frame = new JFrame("Valorant Translator");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setResizable(false);
        frame.setAlwaysOnTop(true);

        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(new EmptyBorder(10, 10, 10, 10));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JButton startButton = new JButton("Start");
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        panel.add(startButton, gbc);

        JButton stopButton = new JButton("Stop");
        stopButton.setEnabled(false);
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(stopButton, gbc);

        JLabel fromLabel = new JLabel("From:");
        gbc.gridx = 2;
        gbc.gridy = 0;
        gbc.gridwidth = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.LINE_END;
        panel.add(fromLabel, gbc);

        String[] languages = {"English", "Korean", "Chinese Simplified", "Chinese Traditional", "Japanese"};
        JComboBox<String> fromCombo = new JComboBox<>(languages);
        gbc.gridx = 3;
        gbc.gridy = 0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        gbc.anchor = GridBagConstraints.LINE_START;
        panel.add(fromCombo, gbc);

        JLabel toLabel = new JLabel("To:");
        gbc.gridx = 2;
        gbc.gridy = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.LINE_END;
        panel.add(toLabel, gbc);

        JComboBox<String> toCombo = new JComboBox<>(languages);
        gbc.gridx = 3;
        gbc.gridy = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        gbc.anchor = GridBagConstraints.LINE_START;
        panel.add(toCombo, gbc);

        JLabel gasUrlLabel = new JLabel("URL:");
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.LINE_END;
        panel.add(gasUrlLabel, gbc);

        Preferences prefs = Preferences.userNodeForPackage(Main.class);
        String savedUrl = prefs.get(PREF_KEY_GAS_URL, "");
        JTextField gasUrlField = new JTextField(savedUrl, 20);
        gbc.gridx = 2;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        gbc.anchor = GridBagConstraints.LINE_START;
        panel.add(gasUrlField, gbc);

        JLabel captureModeLabel = new JLabel("Capture Mode:");
        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.LINE_END;
        panel.add(captureModeLabel, gbc);

        String[] captureModes = {"Target Window", "Full Screen"};
        JComboBox<String> captureCombo = new JComboBox<>(captureModes);
        gbc.gridx = 2;
        gbc.gridy = 3;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.LINE_START;
        panel.add(captureCombo, gbc);

        frame.add(panel);
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);

        startButton.addActionListener(e -> {
            String currentUrl = gasUrlField.getText();
            if (currentUrl == null || currentUrl.trim().isEmpty()) {
                JOptionPane.showMessageDialog(frame, "GAS URL을 입력해주세요.", "URL 필요", JOptionPane.WARNING_MESSAGE);
                return;
            }

            prefs.put(PREF_KEY_GAS_URL, currentUrl);

            if (resultsFrame == null || !resultsFrame.isShowing()) {
                resultsFrame = new ResultsFrame(stopButton);
                resultsFrame.setVisible(true);
            }
            resultsFrame.toFront();

            startMonitoring(fromCombo, toCombo, captureCombo, frame, gasUrlField, resultsFrame);
            startButton.setEnabled(false);
            stopButton.setEnabled(true);

        });

        stopButton.addActionListener(e -> {

            stopMonitoring();
            startButton.setEnabled(true);
            stopButton.setEnabled(false);

            if (resultsFrame != null) resultsFrame.dispose();

        });

    }

    private void startMonitoring(JComboBox<String> fromCombo, JComboBox<String> toCombo, JComboBox<String> captureCombo, Component parentComponent, JTextField gasUrlField, ResultsFrame resultsFrame) {

        isRunning = true;

        monitoringThread = new Thread(() -> {

            Tesseract tesseract = new Tesseract();
            tesseract.setDatapath("tessdata");
            String selectedLang = (String) fromCombo.getSelectedItem();
            String aimLang = (String) toCombo.getSelectedItem();
            String tessLang = LANG_MAP.getOrDefault(selectedLang, "eng");
            tesseract.setLanguage(tessLang);
            Robot robot;
            try {
                robot = new Robot();
            } catch (AWTException e) {
                LOGGER.error("Failed to create Robot instance. Check permissions.", e);
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(parentComponent, "Failed to create Robot instance.", "Error", JOptionPane.ERROR_MESSAGE));
                return;
            }

            String captureMode = (String) captureCombo.getSelectedItem();

            while (isRunning) {
                try {
                    BufferedImage screenCapture = null;

                    if ("Target Window".equals(captureMode)) {
                        boolean isCurrentlyActive = isTargetProcessActive();
                        if (isCurrentlyActive && !wasTargetProcessActive) {
                            LOGGER.info("Target process '{}' is now active.", TARGET_PROCESS_NAME);
                        }
                        wasTargetProcessActive = isCurrentlyActive;

                        if (isCurrentlyActive) {
                            screenCapture = robot.createScreenCapture(CHAT_AREA);
                        }
                    } else {
                        screenCapture = robot.createScreenCapture(CHAT_AREA);
                    }

                    if (screenCapture != null) {
                        String currentText = tesseract.doOCR(screenCapture).trim();
                        LOGGER.info("OCR Result: {}", currentText);

                        if (currentText.isEmpty()) {
                            candidateText = "";
                            candidateCount = 0;
                        } else if (!currentText.equals(lastLoggedText)) {
                            if (isSimilar(currentText, candidateText)) {
                                candidateCount++;
                            } else {
                                candidateText = currentText;
                                candidateCount = 1;
                            }

                            if (candidateCount >= CONFIRMATION_THRESHOLD && !isSimilar(candidateText, lastLoggedText)) {
                                String textToTranslate = candidateText;
                                lastLoggedText = candidateText;
                                candidateText = "";
                                candidateCount = 0;

                                if (textToTranslate.length() >= 5) {
                                    String url = gasUrlField.getText();
                                    String transedText = translateText(textToTranslate, selectedLang, aimLang, url);
                                    LOGGER.info("{} → {}", textToTranslate, transedText);

                                    final String original = textToTranslate;
                                    final String translated = transedText;
                                    SwingUtilities.invokeLater(() -> resultsFrame.addResult(original, translated));
                                } else {
                                    LOGGER.info("Skipped translation for short text: '{}'", textToTranslate);
                                }
                            }
                        }
                    }

                    Thread.sleep(REPEAT_TIME);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (TesseractException | IOException | URISyntaxException e) {
                    LOGGER.error("An error occurred during screen capture or translation.", e);
                }
            }
            LOGGER.info("Monitoring stopped.");
        });

        monitoringThread.start();
        LOGGER.info("Monitoring started...");
    }

    private void stopMonitoring() {

        isRunning = false;
        if (monitoringThread != null) monitoringThread.interrupt();

    }

    private boolean isSimilar(String s1, String s2) {

        if (s1 == null && s2 == null) return true;
        if (s1 == null || s2 == null) return false;
        if (s1.isEmpty() && s2.isEmpty()) return true;
        if (s1.isEmpty() || s2.isEmpty()) return false;
        int distance = LevenshteinDistance.getDefaultInstance().apply(s1, s2);
        double maxLength = Math.max(s1.length(), s2.length());
        return (1.0 - (distance / maxLength)) >= SIMILARITY_THRESHOLD;

    }

    private boolean isTargetProcessActive() {

        HWND hwnd = User32.INSTANCE.GetForegroundWindow();
        if (hwnd == null) return false;
        IntByReference pid = new IntByReference();
        User32.INSTANCE.GetWindowThreadProcessId(hwnd, pid);
        WinNT.HANDLE processHandle = Kernel32.INSTANCE.OpenProcess(WinNT.PROCESS_QUERY_INFORMATION | WinNT.PROCESS_VM_READ, false, pid.getValue());

        if (processHandle == null) return false;
        try {

            Memory buffer = new Memory(1024 * 2);
            Psapi.INSTANCE.GetModuleFileNameEx(processHandle, null, buffer, 1024);
            String processPath = buffer.getWideString(0);

            if (processPath.isEmpty()) return false;
            return new File(processPath).getName().equalsIgnoreCase(TARGET_PROCESS_NAME);

        } finally { Kernel32.INSTANCE.CloseHandle(processHandle); }

    }

    private static String translateText(String text, String fromDisplay, String toDisplay, String gasUrl) throws IOException, URISyntaxException {

        String source = TRANSLATOR_LANG_MAP.get(fromDisplay);
        String target = TRANSLATOR_LANG_MAP.get(toDisplay);

        String urlStr = gasUrl +
                "?text=" + URLEncoder.encode(text, StandardCharsets.UTF_8) +
                "&source=" + URLEncoder.encode(source, StandardCharsets.UTF_8) +
                "&target=" + URLEncoder.encode(target, StandardCharsets.UTF_8);

        URI uri = new URI(urlStr);
        URL url = uri.toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");

        try (BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) { return in.readLine(); }

    }

    private static class ResultsFrame extends JFrame {

        private final DefaultTableModel tableModel;
        private final JScrollPane scrollPane;

        public ResultsFrame(JButton stopButton) {

            setTitle("Translation Results");
            setSize(600, 400);
            setLocationRelativeTo(null);
            setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            setAlwaysOnTop(true);

            addWindowListener(new WindowAdapter() {

                @Override
                public void windowClosing(WindowEvent e) { stopButton.doClick(); }

            });

            String[] columnNames = {"Original Text", "Translated Text"};
            tableModel = new DefaultTableModel(columnNames, 0) {

                @Override
                public boolean isCellEditable(int row, int column) { return false; }

            };

            JTable table = new JTable(tableModel);
            table.setFillsViewportHeight(true);

            Font font = new Font(table.getFont().getName(), Font.PLAIN, 15);
            table.setFont(font);
            table.setRowHeight(font.getSize() + 10);

            DefaultTableCellRenderer rightRenderer = new DefaultTableCellRenderer();
            rightRenderer.setHorizontalAlignment(SwingConstants.RIGHT);
            table.getColumnModel().getColumn(1).setCellRenderer(rightRenderer);

            scrollPane = new JScrollPane(table);
            add(scrollPane, BorderLayout.CENTER);

        }

        public void addResult(String original, String translated) {

            tableModel.addRow(new Object[]{original, translated});
            SwingUtilities.invokeLater(() -> scrollPane.getVerticalScrollBar().setValue(scrollPane.getVerticalScrollBar().getMaximum()));

        }

    }

}