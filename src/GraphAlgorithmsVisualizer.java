
import javax.swing.*;
import javax.swing.Timer;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;

/**
 * GraphAlgorithmsVisualizer.java
 *
 * Single-file Java Swing application that visualizes BFS, DFS, Dijkstra and Bellman-Ford
 * on a predefined graph. Use Run to produce actions, Step to advance a single action,
 * Play to animate, and Reset to clear visuals.
 *
 * Compile: javac GraphAlgorithmsVisualizer.java
 * Run:     java GraphAlgorithmsVisualizer
 */
public class GraphAlgorithmsVisualizer {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            VisualizerFrame frame = new VisualizerFrame();
            frame.setVisible(true);
        });
    }
}

/* ------------------------------
   Graph model classes
   ------------------------------ */

class GNode {
    String id;
    int x, y;
    GNode(String id, int x, int y) { this.id = id; this.x = x; this.y = y; }
}

class GEdge {
    String u, v;
    int weight;
    GEdge(String u, String v, int weight) { this.u = u; this.v = v; this.weight = weight; }
}

/* ------------------------------
   Actions for animation
   ------------------------------ */

enum ActionType { LOG, VISIT_NODE, PROCESS_NODE, INSPECT_EDGE, RELAX_EDGE, FINAL_PATH }

class Action {
    ActionType type;
    String a, b; // node ids or edge endpoints
    int oldDist, newDist;
    String message;
    List<String> path; // for FINAL_PATH

    static Action log(String message) {
        Action a = new Action(); a.type = ActionType.LOG; a.message = message; return a;
    }
    static Action visit(String node) {
        Action a = new Action(); a.type = ActionType.VISIT_NODE; a.a = node; return a;
    }
    static Action process(String node) {
        Action a = new Action(); a.type = ActionType.PROCESS_NODE; a.a = node; return a;
    }
    static Action inspect(String u, String v) {
        Action a = new Action(); a.type = ActionType.INSPECT_EDGE; a.a = u; a.b = v; return a;
    }
    static Action relax(String u, String v, int oldD, int newD) {
        Action a = new Action(); a.type = ActionType.RELAX_EDGE; a.a = u; a.b = v; a.oldDist = oldD; a.newDist = newD; return a;
    }
    static Action finalPath(List<String> path) {
        Action a = new Action(); a.type = ActionType.FINAL_PATH; a.path = path; return a;
    }
}

/* ------------------------------
   Visualizer Frame (UI)
   ------------------------------ */

class VisualizerFrame extends JFrame {
    // Graph data
    private final Map<String, GNode> nodes = new LinkedHashMap<>();
    private final List<GEdge> edges = new ArrayList<>();
    private final Map<String, List<GEdge>> adj = new HashMap<>();

    // UI components
    private final DrawPanel drawPanel;
    private final JComboBox<String> algoBox;
    private final JComboBox<String> startBox;
    private final JComboBox<String> endBox;
    private final JButton runBtn, stepBtn, playBtn, resetBtn;
    private final JSlider speedSlider;
    private final JTextArea logArea;

    // Animation state
    private List<Action> actions = new ArrayList<>();
    private int actionIndex = 0;
    private Timer playTimer;
    private final int NODE_RADIUS = 24;

    // Visual highlight state
    private final Set<String> visitedNodes = new HashSet<>();
    private final Set<String> processingNodes = new HashSet<>();
    private final Set<String> inspectedEdges = new HashSet<>(); // key = "A-B" sorted
    private final Set<String> relaxedEdges = new HashSet<>();
    private List<String> finalPath = new ArrayList<>();

    VisualizerFrame() {
        setTitle("Graph Algorithms Visualizer — BFS DFS Dijkstra Bellman-Ford");
        setSize(980, 650);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        // Build predefined graph
        buildGraph();

        // Left: drawing panel
        drawPanel = new DrawPanel(nodes, edges, NODE_RADIUS,
                visitedNodes, processingNodes, inspectedEdges, relaxedEdges, finalPath);
        add(drawPanel, BorderLayout.CENTER);

        // Right: controls
        JPanel right = new JPanel();
        right.setPreferredSize(new Dimension(320, getHeight()));
        right.setLayout(new BorderLayout());
        add(right, BorderLayout.EAST);

        // Top controls
        JPanel controls = new JPanel();
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.setBorder(BorderFactory.createEmptyBorder(10,10,10,10));

        algoBox = new JComboBox<>(new String[]{"BFS", "DFS", "Dijkstra", "Bellman-Ford"});
        startBox = new JComboBox<>(nodes.keySet().toArray(new String[0]));
        endBox = new JComboBox<>(nodes.keySet().toArray(new String[0]));

        controls.add(new JLabel("Algorithm:")); controls.add(algoBox);
        controls.add(Box.createVerticalStrut(8));
        controls.add(new JLabel("Start Node:")); controls.add(startBox);
        controls.add(Box.createVerticalStrut(8));
        controls.add(new JLabel("End Node (for path):")); controls.add(endBox);
        controls.add(Box.createVerticalStrut(8));

        runBtn = new JButton("Run");
        stepBtn = new JButton("Step");
        playBtn = new JButton("Play");
        resetBtn = new JButton("Reset");

        JPanel row = new JPanel(new GridLayout(2,2,6,6));
        row.add(runBtn); row.add(stepBtn); row.add(playBtn); row.add(resetBtn);
        controls.add(row);

        controls.add(Box.createVerticalStrut(12));
        controls.add(new JLabel("Speed (ms per step)"));
        speedSlider = new JSlider(50, 1200, 400);
        speedSlider.setMajorTickSpacing(350);
        speedSlider.setMinorTickSpacing(100);
        speedSlider.setPaintTicks(true);
        controls.add(speedSlider);

        right.add(controls, BorderLayout.NORTH);

        // Log area
        logArea = new JTextArea();
        logArea.setEditable(false);
        JScrollPane sp = new JScrollPane(logArea);
        sp.setPreferredSize(new Dimension(300, 250));
        right.add(sp, BorderLayout.CENTER);

        // Hook actions
        runBtn.addActionListener(e -> onRun());
        stepBtn.addActionListener(e -> onStep());
        playBtn.addActionListener(e -> onPlayPause());
        resetBtn.addActionListener(e -> onReset());

        // Timer for playing
        playTimer = new Timer(speedSlider.getValue(), evt -> {
            if (actionIndex < actions.size()) {
                applyAction(actions.get(actionIndex++));
                drawPanel.repaint();
            } else {
                playTimer.stop();
                playBtn.setText("Play");
            }
        });
        // Update timer delay when slider changes
        speedSlider.addChangeListener(e -> playTimer.setDelay(speedSlider.getValue()));

        setLocationRelativeTo(null);
    }

    private void buildGraph() {
        // define nodes with positions
        nodes.put("A", new GNode("A", 120, 120));
        nodes.put("B", new GNode("B", 360, 80));
        nodes.put("C", new GNode("C", 600, 120));
        nodes.put("D", new GNode("D", 120, 420));
        nodes.put("E", new GNode("E", 360, 360));
        nodes.put("F", new GNode("F", 600, 420));

        // helper to add edges
        addEdge("A","B",2);
        addEdge("A","D",4);
        addEdge("B","C",1);
        addEdge("B","E",3);
        addEdge("C","F",5);
        addEdge("D","E",1);
        addEdge("E","F",2);
    }

    private void addEdge(String u, String v, int w) {
        edges.add(new GEdge(u, v, w));
        adj.computeIfAbsent(u, k -> new ArrayList<>()).add(new GEdge(u,v,w));
        adj.computeIfAbsent(v, k -> new ArrayList<>()).add(new GEdge(v,u,w));
    }

    private void log(String s) {
        logArea.append(s + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private void onRun() {
        resetVisualState();
        actions.clear();
        actionIndex = 0;
        finalPath.clear();
        logArea.setText("");

        String algo = (String) algoBox.getSelectedItem();
        String start = (String) startBox.getSelectedItem();
        String end = (String) endBox.getSelectedItem();

        log("Running " + algo + " from " + start + (algo.equals("BFS")||algo.equals("DFS") ? "" : (" to " + end)));

        switch (algo) {
            case "BFS": runBFS(start, end); break;
            case "DFS": runDFS(start, end); break;
            case "Dijkstra": runDijkstra(start, end); break;
            case "Bellman-Ford": runBellmanFord(start, end); break;
        }

        if (actions.isEmpty()) {
            log("No actions generated.");
        } else {
            log("Generated " + actions.size() + " actions. Use Step or Play.");
        }
    }

    private void applyAction(Action action) {
        switch (action.type) {
            case LOG:
                log(action.message);
                break;
            case VISIT_NODE:
                visitedNodes.add(action.a);
                log("Visited node " + action.a);
                break;
            case PROCESS_NODE:
                processingNodes.clear();
                processingNodes.add(action.a);
                log("Processing node " + action.a);
                break;
            case INSPECT_EDGE:
                inspectedEdges.add(edgeKey(action.a, action.b));
                log("Inspect edge " + action.a + " - " + action.b);
                break;
            case RELAX_EDGE:
                inspectedEdges.add(edgeKey(action.a, action.b));
                relaxedEdges.add(edgeKey(action.a, action.b));
                log("Relax edge " + action.a + "->" + action.b + " : " + action.oldDist + " -> " + action.newDist);
                break;
            case FINAL_PATH:
                finalPath = new ArrayList<>(action.path);
                log("Final path: " + String.join(" -> ", finalPath));
                break;
        }
    }

    private void onStep() {
        if (actionIndex < actions.size()) {
            applyAction(actions.get(actionIndex++));
            drawPanel.repaint();
        } else {
            log("No more steps.");
            playTimer.stop();
            playBtn.setText("Play");
        }
    }

    private void onPlayPause() {
        if (playTimer.isRunning()) {
            playTimer.stop();
            playBtn.setText("Play");
        } else {
            playTimer.setDelay(speedSlider.getValue());
            playTimer.start();
            playBtn.setText("Pause");
        }
    }

    private void onReset() {
        resetVisualState();
        actions.clear();
        actionIndex = 0;
        finalPath.clear();
        logArea.setText("");
        drawPanel.repaint();
    }

    private void resetVisualState() {
        visitedNodes.clear();
        processingNodes.clear();
        inspectedEdges.clear();
        relaxedEdges.clear();
        finalPath.clear();
    }

    private String edgeKey(String a, String b) {
        String[] arr = new String[]{a,b}; Arrays.sort(arr); return arr[0] + "-" + arr[1];
    }

    /* ------------------------------
       Algorithm implementations:
       Each pushes Action objects into `actions` list for the animator
       ------------------------------ */

    private void runBFS(String start, String end) {
        // BFS (unweighted) - records visit order; reconstruct path using parent map
        Queue<String> q = new LinkedList<>();
        Set<String> vis = new HashSet<>();
        Map<String, String> parent = new HashMap<>();

        q.add(start); vis.add(start);
        actions.add(Action.log("BFS: start=" + start));
        actions.add(Action.visit(start));

        boolean found = false;
        while (!q.isEmpty()) {
            String u = q.poll();
            actions.add(Action.process(u));
            if (u.equals(end)) { found = true; break; }
            for (GEdge e : adj.getOrDefault(u, Collections.emptyList())) {
                String v = e.v;
                actions.add(Action.inspect(u, v));
                if (!vis.contains(v)) {
                    vis.add(v);
                    parent.put(v, u);
                    actions.add(Action.visit(v));
                    q.add(v);
                    if (v.equals(end)) { found = true; break; }
                }
            }
            if (found) break;
        }

        if (found) {
            List<String> path = reconstructPath(parent, start, end);
            actions.add(Action.finalPath(path));
        } else {
            actions.add(Action.log("No path found (BFS)."));
        }
    }

    private void runDFS(String start, String end) {
        actions.add(Action.log("DFS: start=" + start));
        Set<String> vis = new HashSet<>();
        Map<String, String> parent = new HashMap<>();
        boolean[] finished = new boolean[1]; // wrapper so lambda can modify
        // iterative DFS using stack to record inspection order
        Deque<String> stack = new ArrayDeque<>();
        stack.push(start);
        actions.add(Action.visit(start));
        vis.add(start);

        while (!stack.isEmpty()) {
            String u = stack.pop();
            actions.add(Action.process(u));
            if (u.equals(end)) break;
            // push neighbors in reverse to mimic recursive order
            List<GEdge> neighbors = new ArrayList<>(adj.getOrDefault(u, Collections.emptyList()));
            Collections.reverse(neighbors);
            for (GEdge e : neighbors) {
                String v = e.v;
                actions.add(Action.inspect(u, v));
                if (!vis.contains(v)) {
                    vis.add(v); parent.put(v, u);
                    actions.add(Action.visit(v));
                    stack.push(v);
                }
            }
        }
        if (parent.containsKey(end) || start.equals(end)) {
            List<String> path = reconstructPath(parent, start, end);
            actions.add(Action.finalPath(path));
        } else {
            actions.add(Action.log("No path found (DFS)."));
        }
    }

    private void runDijkstra(String start, String end) {
        actions.add(Action.log("Dijkstra: start=" + start));
        // distances and previous
        Map<String, Integer> dist = new HashMap<>();
        Map<String, String> prev = new HashMap<>();
        for (String id : nodes.keySet()) dist.put(id, Integer.MAX_VALUE);
        dist.put(start, 0);

        // priority queue of (dist, node)
        PriorityQueue<Map.Entry<String,Integer>> pq =
                new PriorityQueue<>(Comparator.comparingInt(Map.Entry::getValue));
        pq.add(new AbstractMap.SimpleEntry<>(start, 0));
        actions.add(Action.visit(start));

        while (!pq.isEmpty()) {
            Map.Entry<String,Integer> cur = pq.poll();
            String u = cur.getKey();
            int d = cur.getValue();
            if (d != dist.get(u)) continue;
            actions.add(Action.process(u));
            if (u.equals(end)) break;
            for (GEdge e : adj.getOrDefault(u, Collections.emptyList())) {
                String v = e.v; int w = e.weight;
                actions.add(Action.inspect(u, v));
                int old = dist.get(v);
                if (dist.get(u) + w < old) {
                    dist.put(v, dist.get(u) + w);
                    prev.put(v, u);
                    pq.add(new AbstractMap.SimpleEntry<>(v, dist.get(v)));
                    actions.add(Action.relax(u, v, old==Integer.MAX_VALUE? Integer.MAX_VALUE : old, dist.get(v)));
                    actions.add(Action.visit(v));
                }
            }
        }
        if (prev.containsKey(end) || start.equals(end)) {
            List<String> path = reconstructPath(prev, start, end);
            actions.add(Action.finalPath(path));
            actions.add(Action.log("Distance to " + end + " = " + dist.get(end)));
        } else {
            actions.add(Action.log("No path found (Dijkstra)."));
        }
    }

    private void runBellmanFord(String start, String end) {
        actions.add(Action.log("Bellman-Ford: start=" + start));
        List<String> ids = new ArrayList<>(nodes.keySet());
        Map<String, Integer> dist = new HashMap<>();
        Map<String, String> prev = new HashMap<>();
        for (String id : ids) dist.put(id, Integer.MAX_VALUE);
        dist.put(start, 0);

        // collect undirected edges in single list (with direction both ways)
        List<GEdge> allEdges = new ArrayList<>();
        for (GEdge e : edges) {
            allEdges.add(new GEdge(e.u,e.v,e.weight));
            allEdges.add(new GEdge(e.v,e.u,e.weight));
        }

        int n = ids.size();
        for (int i = 1; i <= n-1; i++) {
            actions.add(Action.log("Iteration " + i));
            boolean changed = false;
            for (GEdge e : allEdges) {
                String u = e.u, v = e.v; int w = e.weight;
                actions.add(Action.inspect(u, v));
                int du = dist.get(u), dv = dist.get(v);
                int old = dv;
                if (du != Integer.MAX_VALUE && du + w < dv) {
                    dist.put(v, du + w);
                    prev.put(v, u);
                    changed = true;
                    actions.add(Action.relax(u, v, old==Integer.MAX_VALUE? Integer.MAX_VALUE : old, dist.get(v)));
                }
            }
            if (!changed) break;
        }

        // check negative cycles (not expected in this graph)
        boolean negCycle = false;
        for (GEdge e : allEdges) {
            String u = e.u, v = e.v; int w = e.weight;
            if (dist.get(u) != Integer.MAX_VALUE && dist.get(u) + w < dist.get(v)) {
                negCycle = true;
                break;
            }
        }
        if (negCycle) {
            actions.add(Action.log("Negative-weight cycle detected."));
        } else if (prev.containsKey(end) || start.equals(end)) {
            List<String> path = reconstructPath(prev, start, end);
            actions.add(Action.finalPath(path));
            actions.add(Action.log("Distance to " + end + " = " + dist.get(end)));
        } else {
            actions.add(Action.log("No path found (Bellman-Ford)."));
        }
    }

    private List<String> reconstructPath(Map<String, String> prev, String start, String end) {
        List<String> path = new ArrayList<>();
        String cur = end;
        if (start.equals(end)) { path.add(start); return path; }
        while (cur != null && !cur.equals(start)) {
            path.add(cur);
            cur = prev.get(cur);
        }
        if (cur == null) return Collections.emptyList();
        path.add(start);
        Collections.reverse(path);
        return path;
    }
}

/* ------------------------------
   Draw panel
   ------------------------------ */

class DrawPanel extends JPanel {
    private final Map<String, GNode> nodes;
    private final List<GEdge> edges;
    private final int nodeR;
    private final Set<String> visited, processing;
    private final Set<String> inspectedEdges, relaxedEdges;
    private final List<String> finalPath;

    DrawPanel(Map<String,GNode> nodes, List<GEdge> edges, int nodeR,
              Set<String> visited, Set<String> processing,
              Set<String> inspectedEdges, Set<String> relaxedEdges,
              List<String> finalPath) {
        this.nodes = nodes; this.edges = edges; this.nodeR = nodeR;
        this.visited = visited; this.processing = processing;
        this.inspectedEdges = inspectedEdges; this.relaxedEdges = relaxedEdges;
        this.finalPath = finalPath;
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(620, 620));
    }

    private String edgeKey(String a, String b) {
        String[] arr = new String[]{a,b}; Arrays.sort(arr); return arr[0] + "-" + arr[1];
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        // draw edges
        Graphics2D g2 = (Graphics2D) g;
        g2.setStroke(new BasicStroke(4f));
        for (GEdge e : edges) {
            GNode na = nodes.get(e.u), nb = nodes.get(e.v);
            String key = edgeKey(e.u, e.v);
            if (relaxedEdges.contains(key)) g2.setColor(new Color(0x3d85c6)); // blue for relaxed
            else if (inspectedEdges.contains(key)) g2.setColor(new Color(0xe06666)); // red for inspected
            else g2.setColor(new Color(0x999999));
            g2.drawLine(na.x, na.y, nb.x, nb.y);
            // weight label
            int mx = (na.x + nb.x)/2, my = (na.y + nb.y)/2;
            g2.setColor(Color.BLACK);
            g2.setFont(g2.getFont().deriveFont(Font.BOLD, 14f));
            g2.drawString(String.valueOf(e.weight), mx+6, my-6);
        }

        // highlight final path edges (draw on top)
        if (finalPath != null && finalPath.size() >= 2) {
            g2.setStroke(new BasicStroke(6f));
            g2.setColor(new Color(0x3d85c6));
            for (int i=0;i<finalPath.size()-1;i++){
                GNode na = nodes.get(finalPath.get(i));
                GNode nb = nodes.get(finalPath.get(i+1));
                g2.drawLine(na.x, na.y, nb.x, nb.y);
            }
        }

        // draw nodes
        for (Map.Entry<String, GNode> en : nodes.entrySet()) {
            String id = en.getKey(); GNode n = en.getValue();
            Color fill = Color.WHITE;
            if (processing.contains(id)) fill = new Color(0xE06666); // currently processing
            else if (finalPath.contains(id)) fill = new Color(0x3d85c6); // path
            else if (visited.contains(id)) fill = new Color(0x6aa84f); // visited

            g2.setColor(fill);
            g2.fillOval(n.x - nodeR, n.y - nodeR, nodeR*2, nodeR*2);
            g2.setColor(Color.BLACK);
            g2.setStroke(new BasicStroke(3f));
            g2.drawOval(n.x - nodeR, n.y - nodeR, nodeR*2, nodeR*2);

            g2.setFont(g2.getFont().deriveFont(Font.BOLD, 16f));
            g2.drawString(id, n.x - 6, n.y + 6);
        }
    }
}
