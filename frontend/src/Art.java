package frontend;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.shape.*;
import javafx.scene.transform.Scale;
import org.w3c.dom.*;
import javax.xml.parsers.DocumentBuilderFactory;
import java.util.Objects;

/** Draws the supplied SVG line art with JavaFX shapes. */
final class Art {
    private Art() {}
    static Node icon(String name, double size, String color) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Element root;
            try(var asset=Objects.requireNonNull(Art.class.getResourceAsStream("/icons/"+name+".svg"))) {
                root=factory.newDocumentBuilder().parse(asset).getDocumentElement();
            }
            Group group = new Group();
            add(root, group, color);
            String view = root.getAttribute("viewBox");
            double width = view.isBlank() ? 24 : Double.parseDouble(view.split("\\s+")[2]);
            group.getTransforms().add(new Scale(size / width, size / width));
            return new Group(group);
        } catch (Exception e) {
            return new javafx.scene.control.Label("•");
        }
    }
    private static void add(Element element, Group parent, String color) {
        String tag = element.getTagName();
        Shape shape = null;
        switch (tag) {
            case "path" -> shape = new SVGPath() {{ setContent(element.getAttribute("d")); }};
            case "circle" -> shape = new Circle(number(element,"cx"), number(element,"cy"), number(element,"r"));
            case "rect" -> { Rectangle rectangle=new Rectangle(number(element,"x"),number(element,"y"),number(element,"width"),number(element,"height"));if(element.hasAttribute("rx")){rectangle.setArcWidth(number(element,"rx")*2);rectangle.setArcHeight(number(element,"rx")*2);}shape=rectangle; }
            case "line" -> shape = new Line(number(element,"x1"),number(element,"y1"),number(element,"x2"),number(element,"y2"));
        }
        if (shape != null) {
            String fill = element.getAttribute("fill");
            if (fill.isBlank()) fill = element.getParentNode() instanceof Element p ? p.getAttribute("fill") : "";
            shape.setFill(fill.equals("currentColor") || fill.isBlank() || fill.equals("none") ? Color.TRANSPARENT : Color.web(fill));
            String stroke = element.getAttribute("stroke");
            if (stroke.isBlank()) stroke = element.getParentNode() instanceof Element p ? p.getAttribute("stroke") : "";
            shape.setStroke(stroke.equals("none") || stroke.isBlank() || stroke.equals("currentColor") ? Color.TRANSPARENT : Color.web(stroke));
            shape.setStyle((fill.equals("currentColor") ? "-fx-fill:"+color+";" : "")
                    + (stroke.isBlank() || stroke.equals("currentColor") ? "-fx-stroke:"+color+";" : ""));
            shape.setStrokeWidth(element.hasAttribute("stroke-width") ? number(element,"stroke-width") : element.getParentNode() instanceof Element p && p.hasAttribute("stroke-width") ? number(p,"stroke-width") : 1.7);
            shape.setStrokeLineCap(StrokeLineCap.ROUND);
            shape.setStrokeLineJoin(StrokeLineJoin.ROUND);
            parent.getChildren().add(shape);
        }
        NodeList children = element.getChildNodes();
        for (int i=0;i<children.getLength();i++) if (children.item(i) instanceof Element child) add(child,parent,color);
    }
    private static double number(Element e,String key) { try { return Double.parseDouble(e.getAttribute(key)); } catch(Exception x) { return 0; } }
}
