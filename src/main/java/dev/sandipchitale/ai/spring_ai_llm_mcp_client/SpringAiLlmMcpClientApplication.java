package dev.sandipchitale.ai.spring_ai_llm_mcp_client;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.mcp.customizer.McpSyncClientCustomizer;
import org.springframework.boot.Banner;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.ConfigurableEnvironment;

import javax.swing.*;
import javax.swing.border.AbstractBorder;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.geom.Area;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDateTime;
import java.util.*;
import java.util.List;

@SpringBootApplication
public class SpringAiLlmMcpClientApplication {

    public static final String DEFAULT_MODEL = "Llama3.1:8b";

    private static final String DEFAULT_SYSTEM_PROMPT = """
                You are a polite and helpful agent. Respond to user's question using what you know. If you don't know the answer simply say 'Sorry, I dont know.'
                """;

    private static String CONVERSATION_ID = UUID.randomUUID().toString();

    record Model(String id){};
    record Models(Set<Model> data){};

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(SpringAiLlmMcpClientApplication.class);
        app.setBannerMode(Banner.Mode.OFF);

        app.addInitializers(context -> {
            ConfigurableEnvironment env = context.getEnvironment();
            boolean gui = env.matchesProfiles("GUI");
            if (gui) {
                System.setProperty("java.awt.headless", "false");
            } else {
                System.setProperty("java.awt.headless", "true");
            }
        });

        ConfigurableApplicationContext context = app.run(args);
    }

    @Bean
    public ChatMemoryRepository chatMemoryRepository() {
        return new InMemoryChatMemoryRepository();
    }

    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository chatMemoryRepository) {
        // You can customize the window size here, for example
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .build();
    }

    @Bean
    McpSyncClientCustomizer samplingCustomizer() {
        return (name, mcpClientSpec) -> {
            if ("spring-ai-mcp-server".equals(name)) {
                mcpClientSpec.sampling((McpSchema.CreateMessageRequest llmRequest) -> {
                    llmRequest.messages().forEach((McpSchema.SamplingMessage samplingMessage) -> {
                        System.out.println("For LLM: " + ((McpSchema.TextContent) samplingMessage.content()).text() + " from MCP Server: " + name);
                    });
                    String pong = "Pong: " + String.valueOf(LocalDateTime.now());
                    System.out.println("Sending: " + pong  + " to MCP Server: " + name);
                    return McpSchema.CreateMessageResult.builder().content(new McpSchema.TextContent(pong)).build();
                });
            }
        };
    }

    @Bean
    @Profile({"default", "CLI"})
    public CommandLineRunner clr(List<McpSyncClient> mcpSyncClients,
                                 SyncMcpToolCallbackProvider toolCallbackProvider,
                                 ChatMemory chatMemory,
                                 ChatModel chatModel) {
        return (String... args) -> {
            String modelName = System.getenv("SPRING_AI_MODEL");
            if (modelName == null) {
                modelName = DEFAULT_MODEL;
            }

            ChatClient chatClient = getChatClient(toolCallbackProvider, chatMemory, chatModel);

            System.out.println("Spring AI LLM with Streamable HTTP MCP Client Application");
            System.out.println("Type exit to quit.");
            System.out.println("Type reset to start new conversation.");
            System.out.println();
            System.out.println();

            Prompt prompt;
            ChatResponse response;
            Scanner input = new Scanner(System.in);
            while (true) {
                System.out.print("Ask question (type exit to quit) : ");
                String userAsks = input.nextLine();
                if ("exit".equalsIgnoreCase(userAsks)) {
                    System.out.println("Bye!");
                    break;
                } else if ("reset".equalsIgnoreCase(userAsks)) {
                    chatMemory.clear(CONVERSATION_ID);
                    continue;
                }

                prompt = new Prompt(userAsks);
                response = chatClient.prompt(prompt).call().chatResponse();
                System.out.println(response.getResult().getOutput().getText());
            }

            System.exit(0);
        };
    }

    @Bean
    @Profile("GUI")
    public CommandLineRunner gui(List<McpSyncClient> mcpSyncClients,
                                 SyncMcpToolCallbackProvider toolCallbackProvider,
                                 ChatMemory chatMemory,
                                 ChatModel chatModel) {
        return (String... args) -> {
            String modelName = System.getenv("SPRING_AI_MODEL");
            if (modelName == null) {
                modelName = DEFAULT_MODEL;
            }

            ChatClient chatClient = getChatClient(toolCallbackProvider, chatMemory, chatModel);

            JFrame frame = new JFrame("🤖 Chatbot (Spring AI LLM with Streamable HTTP MCP Client)");

            JPanel contentPane = new JPanel();

            contentPane.setLayout(new BorderLayout(5,5));
            contentPane.setBorder(BorderFactory.createEmptyBorder(10,10,10,10));

            JComboBox<String> modelsCombobox = new JComboBox<>();
            modelsCombobox.addItem(DEFAULT_MODEL);
            contentPane.add(modelsCombobox, BorderLayout.NORTH);

            JPanel conversationPanel = new JPanel();
            conversationPanel.setMaximumSize(new Dimension(900, 9000));
            conversationPanel.setBorder(BorderFactory.createEmptyBorder(10,10, 10, 10));
            conversationPanel.setLayout(new BoxLayout(conversationPanel, BoxLayout.Y_AXIS));
            conversationPanel.setBackground(Color.WHITE);
            JScrollPane conversationPanelScrollPane = new JScrollPane(conversationPanel);
            contentPane.add(conversationPanelScrollPane, BorderLayout.CENTER);

            JPanel promptPanel = new JPanel();
            promptPanel.setLayout(new BorderLayout(0,5));

            JButton newChatButton = new JButton("New 💬");
            promptPanel.add(newChatButton, BorderLayout.NORTH);
            newChatButton.addActionListener((ActionEvent actionEvent) -> {
                chatMemory.clear(CONVERSATION_ID);
                conversationPanel.removeAll();
                conversationPanel.revalidate();
                conversationPanel.repaint();
                conversationPanelScrollPane.revalidate();
                SwingUtilities.invokeLater(() -> {
                    JScrollBar verticalScrollBarAgainAndAgain = conversationPanelScrollPane.getVerticalScrollBar();
                    verticalScrollBarAgainAndAgain.setValue(verticalScrollBarAgainAndAgain.getMaximum());
                });
            });

            JTextArea promptTextArea = new JTextArea("Show me people you know.\n", 5, 50);
            promptTextArea.setToolTipText("Type CMD+ENTER to submit the prompt.");
            promptPanel.add(new JScrollPane(promptTextArea), BorderLayout.CENTER);

            JButton submitButton = new JButton("Submit");
            submitButton.setToolTipText("Click to submit the prompt.");
            promptPanel.add(submitButton, BorderLayout.SOUTH);

            contentPane.add(promptPanel, BorderLayout.SOUTH);

            ActionListener submitActionListener = (ActionEvent actionEvent) -> {
                String prompt = promptTextArea.getText().trim();
                final String userPrompt = prompt;
                if (!prompt.isEmpty()) {
                    if (prompt.contains("\n")) {
                        prompt = prompt.replaceAll("\n", "<br/>");
                    }
                    JLabel promptLabel = new JLabel(String.format("<html>💬&nbsp;&nbsp;You say:<br/><br/>%s", prompt)) {
                        @Override
                        public Dimension getPreferredSize() {
                            Dimension preferredSize = super.getPreferredSize();
                            return new Dimension(650, preferredSize.height);
                        }
                    };
                    promptLabel.setVerticalAlignment(SwingConstants.NORTH);
                    promptLabel.setBackground(Color.LIGHT_GRAY);
                    promptLabel.setBorder(BorderFactory.createCompoundBorder(
                            new TextBubbleBorder(Color.LIGHT_GRAY, 2, 32, 16, false),
                            BorderFactory.createEmptyBorder(10, 20, 20, 20)));
                    conversationPanel.add(promptLabel);
                    promptLabel.setSize(promptLabel.getPreferredSize());
                    JLabel separator = new JLabel(" ");
                    separator.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
                    conversationPanel.add(separator);
                    conversationPanel.validate();
                    conversationPanel.repaint();
                    conversationPanelScrollPane.revalidate();
                    SwingUtilities.invokeLater(() -> {
                        JScrollBar verticalScrollBarAgainAndAgain = conversationPanelScrollPane.getVerticalScrollBar();
                        verticalScrollBarAgainAndAgain.setValue(verticalScrollBarAgainAndAgain.getMaximum());
                        SwingUtilities.invokeLater(() -> {
                            JScrollBar verticalScrollBarAgainAndAgainAndAgain = conversationPanelScrollPane.getVerticalScrollBar();
                            verticalScrollBarAgainAndAgainAndAgain.setValue(verticalScrollBarAgainAndAgainAndAgain.getMaximum());
                        });
                    });

                    submitButton.setEnabled(false);
                    newChatButton.setEnabled(false);
                    contentPane.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                    SwingUtilities.invokeLater(() -> {
                        try {
                            Prompt promptObject= new Prompt(userPrompt);;
                            ChatResponse responseObject = chatClient
                                    .prompt(promptObject)
                                    .call()
                                    .chatResponse();
                            JLabel responseLabel = new JLabel(String.format("<html>🤖&nbsp;&nbsp;says:<br/><br/>%s",
                                    responseObject.getResult().getOutput().getText())) {
                                @Override
                                public Dimension getPreferredSize() {
                                    Dimension preferredSize = super.getPreferredSize();
                                    return new Dimension(650, preferredSize.height);
                                }
                            };
                            responseLabel.setVerticalAlignment(SwingConstants.NORTH);
                            responseLabel.setBackground(Color.WHITE);
                            responseLabel.setBorder(BorderFactory.createCompoundBorder(
                                    new TextBubbleBorder(Color.GRAY, 2, 32, 16),
                                    BorderFactory.createEmptyBorder(10, 20, 20, 20)));
                            conversationPanel.add(responseLabel);
                            JLabel blockSeparator = new JLabel(" ");
                            blockSeparator.setBorder(BorderFactory.createEmptyBorder(10, 5, 10, 5));
                            conversationPanel.add(blockSeparator);
                            conversationPanel.add(new JSeparator());
                            conversationPanel.revalidate();
                            conversationPanel.repaint();
                            conversationPanelScrollPane.revalidate();
                            SwingUtilities.invokeLater(() -> {
                                JScrollBar verticalScrollBarAgain = conversationPanelScrollPane.getVerticalScrollBar();
                                verticalScrollBarAgain.setValue(verticalScrollBarAgain.getMaximum());
                                SwingUtilities.invokeLater(() -> {
                                    JScrollBar verticalScrollBarAgainAndAgain = conversationPanelScrollPane.getVerticalScrollBar();
                                    verticalScrollBarAgainAndAgain.setValue(verticalScrollBarAgainAndAgain.getMaximum());
                                });
                            });
                        } catch (Exception e) {
                            System.err.println(e.getMessage());
                        } finally {
                            submitButton.setEnabled(true);
                            newChatButton.setEnabled(true);
                            contentPane.setCursor(null);
                        }
                    });
                }
                promptTextArea.selectAll();
            };

            submitButton.addActionListener(submitActionListener);
            promptTextArea.addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent keyEvent) {
                    if (keyEvent.isMetaDown() && keyEvent.getKeyCode() == KeyEvent.VK_ENTER) {
                        submitActionListener.actionPerformed(null);
                    }
                }
            });

            frame.setContentPane(contentPane);
            frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            frame.setSize(800, 900);
            frame.setLocationRelativeTo(null); // Center the frame
            frame.setVisible(true);
        };
    }

    private ChatClient getChatClient(SyncMcpToolCallbackProvider toolCallbackProvider,
                                     ChatMemory chatMemory,
                                     ChatModel ollamaModel) {
        MessageChatMemoryAdvisor messageChatMemoryAdvisor = MessageChatMemoryAdvisor
                .builder(chatMemory)
                .conversationId(CONVERSATION_ID).build();
        return ChatClient.builder(ollamaModel)
                .defaultAdvisors(messageChatMemoryAdvisor)
                .defaultSystem(DEFAULT_SYSTEM_PROMPT)
                .defaultToolCallbacks(toolCallbackProvider.getToolCallbacks())
                .build();
    }

    static class TextBubbleBorder extends AbstractBorder {

        private Color color;
        private int thickness = 4;
        private int radii = 8;
        private int pointerSize = 7;
        private Insets insets = null;
        private BasicStroke stroke = null;
        private int strokePad;
        private int pointerPad = 4;
        private boolean left = true;
        RenderingHints hints;

        TextBubbleBorder(
                Color color) {
            this(color, 4, 8, 7);
        }

        TextBubbleBorder(
                Color color, int thickness, int radii, int pointerSize) {
            this.thickness = thickness;
            this.radii = radii;
            this.pointerSize = pointerSize;
            this.color = color;

            stroke = new BasicStroke(thickness);
            strokePad = thickness / 2;

            hints = new RenderingHints(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);

            int pad = radii + strokePad;
            int bottomPad = pad + pointerSize + strokePad;
            insets = new Insets(pad, pad, bottomPad, pad);
        }

        TextBubbleBorder(
                Color color, int thickness, int radii, int pointerSize, boolean left) {
            this(color, thickness, radii, pointerSize);
            this.left = left;
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return insets;
        }

        @Override
        public Insets getBorderInsets(Component c, Insets insets) {
            return getBorderInsets(c);
        }

        @Override
        public void paintBorder(
                Component c,
                Graphics g,
                int x, int y,
                int width, int height) {

            Graphics2D g2 = (Graphics2D) g;

            int bottomLineY = height - thickness - pointerSize;

            RoundRectangle2D.Double bubble = new RoundRectangle2D.Double(
                    0 + strokePad,
                    0 + strokePad,
                    width - thickness,
                    bottomLineY,
                    radii,
                    radii);

            Polygon pointer = new Polygon();

            if (left) {
                // left point
                pointer.addPoint(
                        strokePad + radii + pointerPad,
                        bottomLineY);
                // right point
                pointer.addPoint(
                        strokePad + radii + pointerPad + pointerSize,
                        bottomLineY);
                // bottom point
                pointer.addPoint(
                        strokePad + radii + pointerPad + (pointerSize / 2),
                        height - strokePad);
            } else {
                // left point
                pointer.addPoint(
                        width - (strokePad + radii + pointerPad),
                        bottomLineY);
                // right point
                pointer.addPoint(
                        width - (strokePad + radii + pointerPad + pointerSize),
                        bottomLineY);
                // bottom point
                pointer.addPoint(
                        width - (strokePad + radii + pointerPad + (pointerSize / 2)),
                        height - strokePad);
            }

            Area area = new Area(bubble);
            area.add(new Area(pointer));

            g2.setRenderingHints(hints);

            // Paint the BG color of the parent, everywhere outside the clip
            // of the text bubble.
            Component parent  = c.getParent();
            if (parent!=null) {
                Color bg = parent.getBackground();
                Rectangle rect = new Rectangle(0,0,width, height);
                Area borderRegion = new Area(rect);
                borderRegion.subtract(area);
                g2.setClip(borderRegion);
                g2.setColor(bg);
                g2.fillRect(0, 0, width, height);
                g2.setClip(null);
            }

            g2.setColor(color);
            g2.setStroke(stroke);
            g2.draw(area);
        }
    }

}
