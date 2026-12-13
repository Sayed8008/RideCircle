package frontend;

import backend.*;
import javafx.animation.*;
import javafx.application.*;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.*;
import javafx.util.Duration;
import java.io.File;
import java.nio.file.Files;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

import java.util.function.*;

/** Native RideCircle application. Services own business rules; this class owns only presentation. */
public final class RideCircleApp extends Application {
    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
    private final AuthService auth = new AuthService();
    private final AdminService admin = new AdminService();
    private final RideService rides = new RideService();
    private final CircleService circle = new CircleService();
    private final NotificationService notices = new NotificationService();
    private final Places places = new Places();
    private final RideDisplayService displayService = new RideDisplayService();
    private Map<Long,RideDisplayService.Display> displays = Map.of();
    private final ExecutorService work = Executors.newFixedThreadPool(3, r -> { Thread t=new Thread(r,"ridecircle-db"); t.setDaemon(true); return t; });
    private Stage stage;
    private ScrollPane workspaceScroll;
    private double zoom = 1.0;
    private Label zoomLabel;
    private BorderPane shell;
    private VBox content;
    private Label crumb, userName, unread;
    private StackPane accountAvatar;
    private AuthService.User user;
    private List<Places.Place> locations = List.of();
    private String page = "Home", circleTab = "Connections", journeyTab = "Upcoming", journeyType = "All";
    private boolean circleOnly, availableOnly;
    private LocalTime afterTime;
    private int withinMinutes;
    private Runnable updateWindow;
    private Long fromId, toId, tagId;
    private String transport;
    private LocalDate searchDate;
    private int pageToken;
    private Timeline poll;
    private long latestNoticeId=-1;
    private boolean notificationPollBusy;
    private PathTransition loginDrive;


    private final Map<Label,Instant> countdowns=new HashMap<>();
    

    @Override public void start(Stage primary) {
        stage=primary;
        stage.setTitle("RideCircle · Campus travel");
        stage.setMinWidth(980); stage.setMinHeight(690);
        loginPage();
        stage.show();
    }
    @Override public void stop() { if(poll!=null) poll.stop(); work.shutdownNow(); }

    private <T> void load(Supplier<T> job, Consumer<T> done) {
        work.submit(() -> {
            try {
                T result=job.get();
                Platform.runLater(() -> done.accept(result));
            } catch (Exception e) {
                Platform.runLater(() -> error(e));
            }
        });
    }

    private void act(Runnable job) {
        int token=pageToken;
        load(() -> { job.run(); return true; }, ignored -> {if(token==pageToken)show(page);});
    }
    private void style(Dialog<?> dialog) {
        DialogPane pane=dialog.getDialogPane();
        pane.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/ui/ridecircle.css")).toExternalForm());
        dialog.initStyle(StageStyle.TRANSPARENT);
        pane.getScene().setFill(Color.TRANSPARENT);
        pane.setGraphic(new Region());
        dialog.setOnShowing(e->{
            if(dialog.getHeaderText()==null && !"RideCircle".equals(dialog.getTitle()))dialog.setHeaderText(dialog.getTitle());
            for(ButtonType type:pane.getButtonTypes()){
                if(type.getButtonData()==ButtonBar.ButtonData.OK_DONE)pane.lookupButton(type).getStyleClass().add("primary");
            }
        });
    }
    private void confirm(String title, String message, Runnable action) {
        Dialog<ButtonType> dialog=new Dialog<>();
        style(dialog);dialog.initOwner(stage);dialog.setTitle(title);
        dialog.setContentText(message);
        ButtonType proceed=new ButtonType(title,ButtonBar.ButtonData.OTHER);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL,proceed);
        dialog.getDialogPane().lookupButton(proceed).getStyleClass().add("danger");
        dialog.showAndWait().filter(result->result==proceed).ifPresent(result->action.run());
    }
    private String errorMessage(Throwable error) {
        if (error instanceof java.sql.SQLException || error instanceof IllegalStateException) {
            return "We couldn't save this change. Check your database connection and try again.";
        }
        if (error instanceof java.time.format.DateTimeParseException) {
            return "Enter a valid time in 24-hour format, for example 09:30.";
        }
        if (error instanceof NumberFormatException || error instanceof ArithmeticException) {
            return "Check the fare and duration. Use a positive amount with no more than two decimal places.";
        }
        return error instanceof IllegalArgumentException && error.getMessage()!=null ? error.getMessage() : "Could not complete this action. Please try again.";
    }
    private void error(Throwable error) {
        error.printStackTrace(System.err);
        messageDialog("Couldn't complete this action", errorMessage(error), true);
    }
    private void messageDialog(String title, String message, boolean failed) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("RideCircle");
        style(dialog);
        Label mark = label(failed ? "!" : "✓", failed ? "message-error-icon" : "message-success-icon");
        Label heading = label(title, "section-title");
        Label description = label(message, "sub");
        description.setWrapText(true);
        description.setMaxWidth(390);
        VBox body = stack(14, mark, heading, description);
        body.setPadding(new Insets(22));
        dialog.getDialogPane().setContent(body);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.OK);
        dialog.getDialogPane().lookupButton(ButtonType.OK).getStyleClass().add("primary");
        dialog.showAndWait();
    }
    private ImageView brandImage(String name, double width) {
        ImageView image = new ImageView(new Image(Objects.requireNonNull(getClass().getResourceAsStream("/ui/" + name))));
        image.setFitWidth(width);
        image.setPreserveRatio(true);
        return image;
    }
    private void toast(String message) {
        Popup popup=new Popup();Label note=label(message);note.setStyle("-fx-background-color:#202139;-fx-text-fill:white;-fx-background-radius:10;-fx-padding:14 18;");popup.getContent().add(note);popup.show(stage,stage.getX()+stage.getWidth()-370,stage.getY()+stage.getHeight()-75);PauseTransition wait=new PauseTransition(Duration.seconds(3));wait.setOnFinished(e->popup.hide());wait.play();
    }
    private void info(String message) { toast(message); }
    private static Label label(String text, String... styles) { Label l=new Label(text); l.getStyleClass().addAll(styles); return l; }
    private static Button buttonWithIcon(String icon,String text,String style,Runnable action) {Button button=button(text,style,action);button.setGraphic(Art.icon(icon,16,style!=null&&style.equals("primary")?"#ffffff":"-rc-primary"));return button;}
    private static Button button(String text, String style, Runnable action) { Button b=new Button(text); if(style!=null) b.getStyleClass().add(style); b.setOnAction(e->action.run()); return b; }
    private static Region space() { Region r=new Region(); HBox.setHgrow(r,Priority.ALWAYS); return r; }
    private static HBox row(Node... nodes) { HBox box=new HBox(10,nodes); box.setAlignment(Pos.CENTER_LEFT); return box; }
    private static VBox stack(double gap,Node... nodes) { return new VBox(gap,nodes); }
    private static VBox card(Node... nodes) { VBox b=new VBox(10,nodes); b.getStyleClass().add("card"); return b; }
    private static VBox field(String title,Node input) { VBox box=stack(5,label(title,"field-label"),input); box.setMinWidth(0);box.setMaxWidth(Double.MAX_VALUE);if(input instanceof Region region)region.setMaxWidth(Double.MAX_VALUE); HBox.setHgrow(box,Priority.ALWAYS); return box; }
    private static TextField text(String prompt) { TextField t=new TextField(); t.setPromptText(prompt); return t; }
    private static String initials(String name) { String[] p=name.trim().split("\\s+"); return (p[0].substring(0,1)+(p.length>1?p[p.length-1].substring(0,1):"")).toUpperCase(); }
    private static StackPane avatar(String name,double size) { StackPane a=new StackPane(label(initials(name))); a.getStyleClass().add("avatar"); a.setMinSize(size,size); a.setPrefSize(size,size); a.setMaxSize(size,size); return a; }
    private static String transportName(String value) { return value.equals("CAR")?"Car":value.equals("MICROBUS")?"Microbus":value; }
    private static String money(long paisa) { return "৳"+Fares.taka(paisa).stripTrailingZeros().toPlainString(); }
    private static String share(long totalPaisa,int count) { return "৳"+Fares.share(totalPaisa,count).stripTrailingZeros().toPlainString(); }
    private static String dateTime(Instant i) { return DateTimeFormatter.ofPattern("d MMM · h:mm a").withZone(DHAKA).format(i); }
    private static String dayTime(Instant i) { return (i.atZone(DHAKA).toLocalDate().equals(LocalDate.now(DHAKA))?"Today · ":"")+DateTimeFormatter.ofPattern("h:mm a").withZone(DHAKA).format(i); }
    private static LocalDate today() { return LocalDate.now(DHAKA); }
    private static Node icon(String name,double size) { return Art.icon(name,size,"-rc-primary"); }
    private static StackPane coinTile() {StackPane tile=new StackPane(Art.icon("coins",23,"-rc-success"));tile.setMinSize(34,34);tile.setMaxSize(34,34);tile.getStyleClass().add("coin-tile");return tile;}
    private static HBox titledIcon(String name,String title) { HBox h=row(icon(name,18),label(title)); return h; }
    private void setScene(Parent root) {
        Scene previous=stage.getScene();
        Scene scene=previous==null?new Scene(root,1440,1000):new Scene(root,previous.getWidth(),previous.getHeight());
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/ui/ridecircle.css")).toExternalForm());
        stage.setScene(scene);
        scene.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.isShortcutDown() && (e.getCode()==javafx.scene.input.KeyCode.EQUALS || e.getCode()==javafx.scene.input.KeyCode.ADD)) { changeZoom(.1); e.consume(); }
            else if(e.isShortcutDown() && (e.getCode()==javafx.scene.input.KeyCode.MINUS || e.getCode()==javafx.scene.input.KeyCode.SUBTRACT)) { changeZoom(-.1); e.consume(); }
            else if(e.isShortcutDown() && e.getCode()==javafx.scene.input.KeyCode.DIGIT0) { zoom=1; applyZoom(); e.consume(); }
        });
        applyZoom();
    }
    private void changeZoom(double delta) { zoom=Math.max(.7,Math.min(1.3,Math.round((zoom+delta)*10)/10.0)); applyZoom(); }
    private void applyZoom() {
        if(stage.getScene()==null)return;
        try {
            String css=new String(Objects.requireNonNull(getClass().getResourceAsStream("/ui/ridecircle.css")).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
            java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)px").matcher(css);
            StringBuffer scaled=new StringBuffer();
            while(matcher.find())matcher.appendReplacement(scaled,String.format(java.util.Locale.ROOT,"%.2fpx",Double.parseDouble(matcher.group(1))*zoom));
            matcher.appendTail(scaled);
            java.nio.file.Path file=Files.createTempFile("ridecircle-style-", ".css");Files.writeString(file,scaled);file.toFile().deleteOnExit();
            stage.getScene().getStylesheets().setAll(file.toUri().toString());
            if(zoomLabel!=null)zoomLabel.setText(Math.round(zoom*100)+"%");
        } catch(java.io.IOException e) { error(e); }
    }
    private void smoothScroll(ScrollPane scroll) {
        Timeline motion=new Timeline();
        var target=new javafx.beans.property.SimpleDoubleProperty();
        boolean reduced="1".equals(System.getenv("RIDECIRCLE_REDUCED_MOTION"));
        scroll.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED,e->motion.stop());
        scroll.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED,e->motion.stop());
        scroll.contentProperty().addListener(o->motion.stop());
        scroll.viewportBoundsProperty().addListener(o->motion.stop());
        scroll.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL,e->{
            if(e.getDeltaY()==0 || e.isShiftDown())return;
            if(e.isControlDown()){
                motion.stop();changeZoom(e.getDeltaY()>0?.1:-.1);e.consume();return;
            }
            // Let nested editors and touch gestures use their own scrolling.
            for(Node n=e.getTarget() instanceof Node node?node:null;n!=null && n!=scroll;n=n.getParent()){
                if(n instanceof ScrollPane || n instanceof TextArea)return;
            }
            if(scroll.getContent()==null)return;
            double overflow=scroll.getContent().getLayoutBounds().getHeight()-scroll.getViewportBounds().getHeight();
            if(overflow<=0)return;
            double current=scroll.getVvalue();
            boolean running=motion.getStatus()==Animation.Status.RUNNING;
            motion.stop();
            double delta=-e.getDeltaY()/overflow;
            if(reduced || e.isDirect() || e.isInertia() || Math.abs(e.getDeltaY())<12){
                scroll.setVvalue(Math.clamp(current+delta,0,1));
            } else {
                // Accumulate fast wheel ticks and reverse immediately on direction changes.
                double base=running && (target.get()-current)*delta>0?target.get():current;
                target.set(Math.clamp(base+delta*2.4,0,1));
                motion.getKeyFrames().setAll(new KeyFrame(Duration.millis(165),
                        new KeyValue(scroll.vvalueProperty(),target.get(),Interpolator.EASE_OUT)));
                motion.playFromStart();
            }
            e.consume();
        });
    }

    private VBox loginArtwork() {
        Pane map=new Pane();
        map.setMinSize(350,200);map.setMaxSize(350,200);
        var route=new javafx.scene.shape.Path(
                new javafx.scene.shape.MoveTo(32,157),
                new javafx.scene.shape.CubicCurveTo(132,157,62,92,166,92),
                new javafx.scene.shape.CubicCurveTo(278,92,211,32,317,32));
        route.getStyleClass().add("campus-route");
        map.getChildren().add(route);
        for(int[] point:new int[][]{{32,157},{166,92},{317,32}}){
            var stop=new javafx.scene.shape.Circle(point[0],point[1],8);
            stop.getStyleClass().add("campus-stop");map.getChildren().add(stop);
        }
        Label start=label("Campus","map-stop"),end=label("Home","map-stop");
        start.relocate(9,176);end.relocate(295,51);
        StackPane marker=new StackPane(icon("car",21));
        marker.getStyleClass().add("map-marker");marker.setPrefSize(40,40);
        marker.setTranslateX(146);marker.setTranslateY(72);
        map.getChildren().addAll(start,end,marker);
        if(!"1".equals(System.getenv("RIDECIRCLE_REDUCED_MOTION"))){
            loginDrive=new PathTransition(Duration.seconds(6),route,marker);
            loginDrive.setAutoReverse(true);
            loginDrive.setCycleCount(Animation.INDEFINITE);
            loginDrive.play();
        }
        VBox art=stack(18,label("RIDECIRCLE   /   CAMPUS TRAVEL","auth-kicker"),
                label("Share the ride.\nSplit the fare.","auth-headline"),map);
        art.getStyleClass().add("auth-art");art.setAlignment(Pos.CENTER_LEFT);
        return art;
    }

    private void loginPage() {
        if(poll!=null)poll.stop();
        countdowns.clear();updateWindow=null;pageToken++;
        TextField identity=text("Student ID or email"),studentId=text("11-digit student ID"),name=text("Full name"),email=text("Your ID@cse.bubt.edu.bd");
        TextField intake=text("e.g. 51"),section=text("e.g. 03");
        intake.setPrefColumnCount(8);section.setPrefColumnCount(8);
        PasswordField password=new PasswordField();password.setPromptText("Password (at least 8 characters)");
        Label title=label("Welcome back","heading"),hint=label("Sign in to RideCircle.","meta"),error=label("","form-error");
        error.setWrapText(true);error.setMaxWidth(340);
        error.managedProperty().bind(error.textProperty().isNotEmpty());
        Button submit=button("Sign in","primary",()->{}),toggle=button("Create an account","text-action",()->{});
        Button adminOption=button("Admin sign in","text-action",this::adminLoginPage);
        submit.setMaxWidth(Double.MAX_VALUE);submit.setDefaultButton(true);
        VBox fields=stack(12);
        VBox form=stack(16,brandImage("brand-logo.png",202),stack(5,title,hint),fields,error,submit,toggle,adminOption);
        form.getStyleClass().add("auth-form");form.setPrefWidth(420);
        final boolean[] registering={false};
        Runnable refresh=()->{
            title.setText(registering[0]?"Join RideCircle":"Welcome back");
            hint.setText(registering[0]?"Create your account and request student verification.":"Sign in with your student ID or email.");
            fields.getChildren().setAll(registering[0]
                    ?List.of(field("Student ID",studentId),field("Full name",name),field("Email",email),
                            row(field("Intake",intake),field("Section",section)),field("Password",password))
                    :List.of(field("Student ID or email",identity),field("Password",password)));
            submit.setText(registering[0]?"Create account":"Sign in");
            toggle.setText(registering[0]?"Already registered? Sign in":"New here? Create an account");
            adminOption.setVisible(!registering[0]);adminOption.setManaged(!registering[0]);
            error.setText("");
            (registering[0]?studentId:identity).requestFocus();
        };
        toggle.setOnAction(e->{registering[0]=!registering[0];password.clear();refresh.run();});
        submit.setOnAction(e->{
            String secret=password.getText();
            if(secret.isBlank() || registering[0] && secret.length()<8){error.setText("Use a password of at least 8 characters.");return;}
            boolean creating=registering[0];
            String login=identity.getText().trim(),id=studentId.getText().trim(),fullName=name.getText().trim(),mail=email.getText().trim();
            if(!creating && login.isBlank()){error.setText("Enter your student ID or email.");return;}
            if(creating)try {AuthService.validateStudentIdentity(id,mail);}
            catch(IllegalArgumentException invalid){error.setText(invalid.getMessage());return;}
            if(creating && (intake.getText().isBlank() || section.getText().isBlank())){
                error.setText("Enter your intake and section.");return;
            }
            form.setDisable(true);error.setText("");submit.setText(creating?"Creating account…":"Signing in…");
            work.submit(()->{
                try {
                    var account=creating?auth.registerStudent(id,fullName,mail,secret,intake.getText(),section.getText()):auth.login(login,secret);
                    Platform.runLater(()->signedIn(account));
                } catch(Exception failure){Platform.runLater(()->{
                    form.setDisable(false);submit.setText(creating?"Create account":"Sign in");
                    error.setText(failure instanceof IllegalStateException?"Can’t reach RideCircle. Check the database connection.":errorMessage(failure));
                });}
            });
        });
        HBox panel=row(loginArtwork(),form);panel.setSpacing(0);panel.setMaxSize(Region.USE_PREF_SIZE,Region.USE_PREF_SIZE);
        panel.getStyleClass().add("auth-panel");
        StackPane root=new StackPane(panel);root.getStyleClass().add("app-shell");setScene(root);
        refresh.run();
    }
    private void adminLoginPage() {
        pageToken++;
        TextField username=text("Admin username");username.setText("admin");
        PasswordField password=new PasswordField();password.setPromptText("Admin password");
        Label error=label("","form-error");error.setWrapText(true);
        error.managedProperty().bind(error.textProperty().isNotEmpty());
        Button signIn=button("Sign in as admin","primary",()->{});
        signIn.setDefaultButton(true);signIn.setMaxWidth(Double.MAX_VALUE);
        signIn.setOnAction(e->{
            String login=username.getText().trim(),secret=password.getText();
            if(login.isBlank() || secret.isBlank()){error.setText("Enter your admin username and password.");return;}
            signIn.setDisable(true);error.setText("");
            int token=pageToken;
            load(()->admin.login(login,secret),valid->{
                if(token!=pageToken)return;
                signIn.setDisable(false);
                if(valid)adminDashboard();else error.setText("Incorrect admin username or password.");
            });
        });
        VBox panel=stack(18,brandImage("brand-logo.png",190),
                label("Administrator","heading"),label("Review student verification requests.","meta"),
                field("Username",username),field("Password",password),error,signIn,
                button("← Back to student sign in","text-action",this::loginPage));
        panel.getStyleClass().addAll("card","admin-login-panel");
        panel.setMaxSize(440,Region.USE_PREF_SIZE);
        StackPane root=new StackPane(panel);root.getStyleClass().add("app-shell");setScene(root);
        username.requestFocus();
    }
    private void signedIn(AuthService.User u) {
        if(loginDrive!=null){loginDrive.stop();loginDrive=null;}
        user=u;
        load(()->auth.isVerified(u.id()),approved->{if(user!=null && user.id()==u.id()) {if(approved)openStudentWorkspace();else pendingVerification();}});
    }
    private void openStudentWorkspace() {
        circleTab="Connections";journeyTab="Upcoming";journeyType="All";tagId=null;
        latestNoticeId=-1;notificationPollBusy=false;
        load(places::all, list -> { locations=list; buildShell(); show("Home"); startPolling(); });
    }
    private void pendingVerification() {
        Label message=label("Your account is ready. An administrator must approve your student email before you can join or publish a ride.","sub");
        message.setWrapText(true);
        VBox panel=stack(18,brandImage("brand-logo.png",190),label("Verification requested","heading"),message);
        panel.getStyleClass().add("card");panel.setMaxSize(500,Region.USE_PREF_SIZE);panel.setPadding(new Insets(32));
        Label state=label("Checking status…","pill");panel.getChildren().add(state);
        long accountId=user.id();
        Runnable refresh=()->load(()->auth.verificationStatus(accountId),status->{
            if(user==null || user.id()!=accountId)return;
            if(status.equals("Verified"))openStudentWorkspace();
            else state.setText(status.equals("Rejected")?"Verification rejected. Contact the administrator.":"Awaiting admin approval");
        });
        panel.getChildren().add(row(button("Check status","primary",refresh),
                button("Sign out",null,()->{user=null;loginPage();})));
        StackPane root=new StackPane(panel);root.getStyleClass().add("app-shell");setScene(root);
        refresh.run();
    }
    private void adminDashboard() {
        int token=++pageToken;
        load(admin::students,students->{if(token==pageToken)renderAdminDashboard(students);});
    }
    private void renderAdminDashboard(List<AdminService.Student> students) {
        Label count=label(students.stream().filter(s->s.state().equals("Pending")).count()+" pending requests","pill","pill-green");
        TextField search=text("Search name or email"),idFilter=text("Student ID");
        ComboBox<String> status=new ComboBox<>();status.getItems().addAll("All","Pending","Verified","Rejected","Not registered");status.setValue("All");
        ComboBox<String> intakeFilter=new ComboBox<>(),sectionFilter=new ComboBox<>(),departmentFilter=new ComboBox<>();
        intakeFilter.getItems().add("All intakes");sectionFilter.getItems().add("All sections");departmentFilter.getItems().add("All departments");
        students.stream().map(AdminService.Student::intake).filter(s->!s.isBlank()).distinct().sorted().forEach(intakeFilter.getItems()::add);
        students.stream().map(AdminService.Student::section).filter(s->!s.isBlank()).distinct().sorted().forEach(sectionFilter.getItems()::add);
        students.stream().map(AdminService.Student::department).filter(s->!s.isBlank()).distinct().sorted().forEach(departmentFilter.getItems()::add);
        intakeFilter.setValue("All intakes");sectionFilter.setValue("All sections");departmentFilter.setValue("All departments");
        HBox.setHgrow(search,Priority.ALWAYS);
        VBox list=stack(10);
        Runnable render=()->{
            list.getChildren().clear();
            String query=search.getText().trim().toLowerCase(Locale.ROOT);
            for(var student:students) {
                if(!status.getValue().equals("All") && !status.getValue().equals(student.state()))continue;
                if(!student.studentId().contains(idFilter.getText().trim()))continue;
                if(!intakeFilter.getValue().equals("All intakes") && !intakeFilter.getValue().equals(student.intake()))continue;
                if(!sectionFilter.getValue().equals("All sections") && !sectionFilter.getValue().equals(student.section()))continue;
                if(!departmentFilter.getValue().equals("All departments") && !departmentFilter.getValue().equals(student.department()))continue;
                if(!student.name().toLowerCase(Locale.ROOT).contains(query)
                        && !student.email().toLowerCase(Locale.ROOT).contains(query))continue;
                Label state=label(student.state(),"pill",student.state().equals("Verified")?"pill-green":"");
                VBox identity=stack(3,label(student.name(),"field-label"),label(student.email(),"meta"),
                        label(student.studentId()+"  ·  "+student.department()+"  ·  Intake "+displayValue(student.intake())+"  ·  Section "+displayValue(student.section()),"meta"));
                HBox line=row(portrait(student.name(),student.photo(),40),identity,space(),state,
                        button("View profile",null,()->adminStudentProfile(student)));
                line.getStyleClass().add("admin-student-row");
                list.getChildren().add(line);
            }
            if(list.getChildren().isEmpty())list.getChildren().add(label("No students match these filters.","meta"));
        };
        search.textProperty().addListener(o->render.run());idFilter.textProperty().addListener(o->render.run());
        status.setOnAction(e->render.run());intakeFilter.setOnAction(e->render.run());sectionFilter.setOnAction(e->render.run());departmentFilter.setOnAction(e->render.run());render.run();
        VBox body=stack(20,
                row(stack(4,label("Student verification","heading"),label("Review requests and manage verified students.","meta")),
                        space(),count,button("Refresh",null,this::adminDashboard),button("Add verified student","primary",this::adminAddStudent),
                        button("Sign out",null,()->{admin.signOut();loginPage();})),
                card(stack(12,row(search,idFilter,status),row(departmentFilter,intakeFilter,sectionFilter))),card(list));
        body.getStyleClass().add("workspace");body.setPadding(new Insets(34));
        ScrollPane scroll=new ScrollPane(body);scroll.setFitToWidth(true);
        BorderPane root=new BorderPane(scroll);root.getStyleClass().add("app-shell");setScene(root);
    }
    private void adminStudentProfile(AdminService.Student student) {
        VBox panel=card(row(portrait(student.name(),student.photo(),72),
                stack(5,label(student.name(),"heading"),label(student.studentId(),"meta"),label(student.state(),"pill"))));
        panel.setPadding(new Insets(24));
        panel.getChildren().addAll(field("Email",label(student.email())),
                field("Account",label(student.hasAccount()?"Registered":"Awaiting registration")),
                field("Department",label(displayValue(student.department()))),
                field("Intake",label(displayValue(student.intake()))),
                field("Section",label(displayValue(student.section()))),
                field("Contact",label(student.contact()==null || student.contact().isBlank()?"Not provided":student.contact())));
        HBox actions=row();
        if(!student.state().equals("Verified"))
            actions.getChildren().add(button("Approve","primary",()->adminChange(()->admin.decide(student.studentId(),true))));
        if(student.state().equals("Pending"))
            actions.getChildren().add(button("Reject",null,()->adminChange(()->admin.decide(student.studentId(),false))));
        if(student.state().equals("Verified"))
            actions.getChildren().add(button("Remove verification","danger",()->confirm("Remove verification",
                    "This student will no longer be able to join or publish rides.",
                    ()->adminChange(()->admin.removeVerified(student.studentId())))));
        panel.getChildren().add(actions);
        VBox page=stack(20,row(button("← Back to students",null,this::adminDashboard)),panel);
        page.getStyleClass().add("workspace");page.setPadding(new Insets(34));
        StackPane root=new StackPane(page);root.setAlignment(Pos.TOP_CENTER);root.getStyleClass().add("app-shell");
        panel.setMaxWidth(700);setScene(root);
    }
    private void adminAddStudent() {
        Dialog<ButtonType> dialog=new Dialog<>();style(dialog);dialog.initOwner(stage);dialog.setTitle("Add verified student");
        TextField id=text("11-digit student ID"),name=text("Full name"),email=text("Your ID@cse.bubt.edu.bd"),intake=text("e.g. 51"),section=text("e.g. 03");
        intake.setPrefColumnCount(8);section.setPrefColumnCount(8);
        ButtonType add=new ButtonType("Add student",ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL,add);
        dialog.getDialogPane().setContent(stack(12,field("Student ID",id),field("Full name",name),field("Email",email),
                row(field("Intake",intake),field("Section",section))));
        dialog.showAndWait().filter(x->x==add).ifPresent(x->adminChange(()->admin.addVerified(id.getText(),name.getText(),email.getText(),intake.getText(),section.getText())));
    }
    private void adminChange(Runnable action) {
        load(()->{action.run();return true;},done->adminDashboard());
    }
    private static String displayValue(String value) { return value==null || value.isBlank()?"—":value; }
    private void buildShell() {
        shell=new BorderPane();shell.getStyleClass().add("app-shell");
        VBox side=new VBox(5); side.getStyleClass().add("sidebar"); side.setPrefWidth(218);
        HBox brand=row(brandImage("brand-logo.png",166));
        brand.setPadding(new Insets(0,8,34,8)); side.getChildren().addAll(brand,label("W O R K S P A C E","nav-label"));
        for(String name:List.of("Home","Instant","Trips","My Circle","My Journeys")) {
            String symbol=switch(name) { case "Home"->"home"; case "Instant"->"zap"; case "Trips"->"calendar"; case "My Circle"->"users"; default->"ticket"; };
            Button nav=button(name,null,()->show(name)); nav.setGraphic(icon(symbol,20)); nav.getStyleClass().add("nav"); nav.setMaxWidth(Double.MAX_VALUE); nav.setUserData(name); side.getChildren().add(nav);
        }
        Region spacer=new Region(); VBox.setVgrow(spacer,Priority.ALWAYS); side.getChildren().add(spacer);
        Button profile=button("Profile",null,()->show("Profile")); profile.setGraphic(icon("user",20)); profile.getStyleClass().add("nav"); profile.setMaxWidth(Double.MAX_VALUE); profile.setUserData("Profile"); side.getChildren().add(profile);
        shell.setLeft(side);
        crumb=label("Home","field-label"); userName=label(user.name()); unread=label("", "pill"); unread.setVisible(false);
        Button bell=button("",null,()->show("Notifications")); bell.setAccessibleText("Notifications");bell.setTooltip(new Tooltip("Notifications"));bell.setGraphic(icon("bell",20));bell.getStyleClass().add("icon-button");
        zoomLabel=label("100%","meta");Button smaller=button("−","text-action",()->changeZoom(-.1));Button bigger=button("+","text-action",()->changeZoom(.1));
        accountAvatar=new StackPane(portrait(user.name(),user.photo(),36));
        Button account=button("", "icon-button",()->show("Profile"));
        account.setGraphic(accountAvatar);account.setAccessibleText("Profile");
        smaller.setAccessibleText("Zoom out");bigger.setAccessibleText("Zoom in");
        HBox top=row(label("Workspace   /","meta"),crumb,space(),smaller,zoomLabel,bigger,bell,unread,account,stack(2,userName,studentBadge())); top.getStyleClass().add("topbar");
        VBox main=new VBox(top); VBox.setVgrow(main,Priority.ALWAYS); shell.setCenter(main);
        ScrollPane scroll=new ScrollPane(); scroll.setFitToWidth(true); scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER); scroll.setStyle("-fx-background-color:transparent;-fx-background:transparent;");
        workspaceScroll=scroll;content=new VBox(20); content.getStyleClass().add("workspace"); scroll.setContent(content);smoothScroll(scroll); VBox.setVgrow(scroll,Priority.ALWAYS); main.getChildren().add(scroll);
        setScene(shell);
    }
    private void show(String target) {
        if(user==null) return;
        boolean navigating=!target.equals(page);
        if(navigating && target.equals("My Circle")){circleQuery="";circleTag=null;}
        if(navigating && (target.equals("Instant") || target.equals("Trips"))) {withinMinutes=0;afterTime=null;searchDate=null;fromId=toId=tagId=null;transport=null;circleOnly=false;availableOnly=false;}
        countdowns.clear();updateWindow=null;page=target;if(workspaceScroll!=null)workspaceScroll.setVvalue(0);content.setPadding(new Insets(30,32,48,32)); pageToken++; int token=pageToken;
        long noticeUser=user.id();
        load(()->notices.unreadCount(noticeUser),count->{
            if(user!=null && user.id()==noticeUser){unread.setText(String.valueOf(count));unread.setVisible(count>0);}
        });
        crumb.setText(target);
        userName.setText(user.name());
        if(shell.getLeft() instanceof VBox side) for(Node n:side.getChildren()) if(n instanceof Button b) { b.getStyleClass().remove("nav-active"); if(target.equals(b.getUserData())) {b.getStyleClass().add("nav-active");if(navigating)b.requestFocus();} }
        if(navigating || content.getChildren().isEmpty()){
            content.getChildren().setAll(label("Loading…","meta"));
            if(!"1".equals(System.getenv("RIDECIRCLE_REDUCED_MOTION"))){
                FadeTransition fade=new FadeTransition(Duration.millis(150),content);
                fade.setFromValue(.82);fade.setToValue(1);fade.play();
            }
        }
        if(target.equals("Notifications"))workspaceScroll.requestFocus();
        switch(target) {
            case "Home" -> load(this::homeData, d -> { if(token==pageToken) home(d); });
            case "Instant", "Trips" -> discover(target.equals("Instant"),token);
            case "My Circle" -> load(() -> new CircleData(circle.connections(user.id(),null),circle.connectionRequests(user.id()),circle.tags(user.id()),circle.connectionTags(user.id())),d->{if(token==pageToken) circlePage(d);});
            case "My Journeys" -> load(() -> {List<Ride> list=rides.journeys(user.id());return new JourneyData(list,displayService.forRides(list,user.id()));},d->{if(token==pageToken) journeys(d);});
            case "Notifications" -> load(this::noticeData,d->{if(token==pageToken) notificationPage(d);});
            case "Profile" -> profilePage();
            default -> content.getChildren().setAll(label("Page unavailable"));
        }
    }
    private record HomeData(List<Ride> journeys,List<NotificationService.Notice> notices,List<Ride> circleRides,Map<Long,RideDisplayService.Display> displays,int connections,int invitations) {}
    private HomeData homeData() {List<Ride> journeys=rides.journeys(user.id()),fromCircle=rides.search(user.id(),true,null,null,null,true);return new HomeData(journeys,notices.inbox(user.id(),0),fromCircle,displayService.forRides(fromCircle,user.id()),circle.connections(user.id(),null).size(),(int)rides.invitations(user.id(),false).stream().filter(i->i.status().equals("PENDING")).count());}
    private record CircleData(List<CircleService.Student> connections,List<CircleService.ConnectionView> requests,List<CircleService.Tag> tags,Map<Long,List<CircleService.Tag>> assignments) {}
    private record NoticeData(List<NotificationService.Notice> notices,List<RideService.Invitation> invitations,Map<Long,Ride> rides,Map<Long,RideDisplayService.Display> displays) {}
    private NoticeData noticeData() {List<NotificationService.Notice> inbox=notices.inbox(user.id(),0);List<RideService.Invitation> invitations=rides.invitations(user.id(),false);Map<Long,Ride> byId=new HashMap<>();for(var invite:invitations) if(invite.status().equals("PENDING")){Ride ride=rides.get(invite.rideId());if(ride!=null)byId.put(ride.id(),ride);}return new NoticeData(inbox,invitations,byId,displayService.forRides(new ArrayList<>(byId.values()),user.id()));}
    private record JourneyData(List<Ride> rides,Map<Long,RideDisplayService.Display> displays) {}
    private record TagData(List<CircleService.Tag> tags,Set<Long> current) {}
    private void startPolling() {
        if(poll!=null) poll.stop();
        int[] ticks={0};
        poll=new Timeline(new KeyFrame(Duration.seconds(1),e->{
            if(++ticks[0]%5==0)refreshNotifications();
            if(withinMinutes>0 && updateWindow!=null)updateWindow.run();
            countdowns.forEach((label,expiry)->{
                long remaining=Math.max(0,(java.time.Duration.between(Instant.now(),expiry).toMillis()+999)/1000);
                boolean showTimer=remaining<=3600;
                label.setVisible(showTimer);
                label.setManaged(showTimer || label.getStyleClass().contains("instant-countdown"));
                if(!showTimer)return;
                String value=remaining==0?"00:00 · Closed":remaining<=60?remaining+" sec left":((remaining+59)/60)+" min left";
                if(value.equals(label.getText()))return;
                label.setText(value);
                label.getStyleClass().removeAll("countdown-warning","countdown-urgent");
                if(remaining<=600)label.getStyleClass().add(remaining<=60?"countdown-urgent":"countdown-warning");
                if(remaining==0 && label.getUserData() instanceof Button action){action.setDisable(true);action.setText("Closed");}
            });
        }));poll.setCycleCount(Animation.INDEFINITE);poll.play();
    }
    private void refreshNotifications() {
        if(user==null || notificationPollBusy)return;
        notificationPollBusy=true;
        long viewer=user.id(),after=latestNoticeId;
        work.submit(()->{
            try {
                var incoming=notices.inbox(viewer,Math.max(0,after));
                int count=notices.unreadCount(viewer);
                Platform.runLater(()->{
                    notificationPollBusy=false;
                    if(user==null || user.id()!=viewer || unread==null)return;
                    unread.setText(String.valueOf(count));unread.setVisible(count>0);
                    if(!incoming.isEmpty())latestNoticeId=Math.max(latestNoticeId,incoming.get(0).id());
                    if(after<0 || incoming.isEmpty())return;
                    toast(incoming.size()==1?incoming.get(0).message():incoming.size()+" new notifications");
                    if(page.equals("Notifications"))show("Notifications");
                });
            }catch(Exception failure){Platform.runLater(()->notificationPollBusy=false);}
        });
    }
    private VBox heading(String title,String subtitle,Node action) {
        HBox line=row(stack(4,label(title,"heading"),label(subtitle,"sub")),space());
        if(action!=null) line.getChildren().add(action);
        return stack(0,line);
    }
    private ComboBox<Places.Place> placeChoice(String prompt,Long selected) {
        ComboBox<Places.Place> box=new ComboBox<>(); box.setPromptText(prompt); box.getItems().addAll(locations);
        for(var p:locations) if(Objects.equals(p.id(),selected)) box.setValue(p);
        box.setMaxWidth(Double.MAX_VALUE); return box;
    }
    private void discover(boolean instant,int token) {
        RideService.SearchFilter filter=new RideService.SearchFilter(instant,instant?null:searchDate,afterTime,fromId,toId,transport,availableOnly,circleOnly,tagId);
        long viewer=user.id();
        load(() -> searchData(viewer,filter), d->{ if(token==pageToken) discoveryPage(instant,d); });
    }
    private record SearchData(List<Ride> rides,List<CircleService.Tag> tags,List<CircleService.Student> friends,Map<Long,RideDisplayService.Display> displays) {}
    private SearchData searchData(long viewer,RideService.SearchFilter filter) {
        List<Ride> found=rides.search(viewer,filter);
        return new SearchData(found,circle.tags(viewer),circle.connections(viewer,null),displayService.forRides(found,viewer));
    }
    private void requestInstant(Ride ride,Button join,Label message) {
        if(join.isDisable())return;
        if(!ride.departure().isAfter(Instant.now())){join.setDisable(true);message.setText("Departure time reached.");return;}
        join.setDisable(true);join.setText("Sending…");message.setText("");
        long viewer=user.id();int token=pageToken;
        work.submit(()->{
            try {
                rides.request(ride.id(),viewer);
                Platform.runLater(()->{
                    join.setText("Requested");
                    message.setText("Waiting for host approval.");
                    if(token==pageToken)toast("Request sent");
                });
            } catch(Exception ex) {
                ex.printStackTrace(System.err);
                Platform.runLater(()->{
                    join.setText("Join");join.setDisable(!ride.departure().isAfter(Instant.now()));
                    message.setText(errorMessage(ex));
                });
            }
        });
    }

    private void discoveryPage(boolean instant,SearchData data) {
        VBox results=stack(8);
        Label count=label("","pill","pill-green");
        HBox title=row(label(instant?"Instant":"Trips","heading"),
                label(instant?"Today · "+today().format(DateTimeFormatter.ofPattern("d MMM")):"Next 30 days","meta"),count,
                space(),buttonWithIcon("plus",instant?"Host ride":"Host trip","primary",()->publishDialog(!instant)));

        var from=placeChoice("Any origin",fromId);
        var to=placeChoice("Any destination",toId);
        ComboBox<String> vehicle=new ComboBox<>();
        vehicle.getItems().addAll("Any transport","CNG","Car","Microbus");
        vehicle.setValue(transport==null?"Any transport":transportName(transport));
        DatePicker date=new DatePicker(searchDate);
        date.setPromptText("Any date");
        ComboBox<Integer> within=new ComboBox<>();
        within.getItems().addAll(0,5,10,15,20,30,45,60,90,120);
        within.setConverter(new javafx.util.StringConverter<>(){
            public String toString(Integer minutes){return minutes==null || minutes==0?"Any time":minutes+" min";}
            public Integer fromString(String value){return "Any time".equals(value)?0:Integer.valueOf(value.replace(" min",""));}
        });
        within.setValue(withinMinutes);
        within.setAccessibleText("Depart within minutes from now");
        HBox fields=row(field("From",from),field("To",to),
                instant?field("Depart within",within):field("Departure",date),field("Transport",vehicle));
        for(Node box:fields.getChildren())((Region)box).setPrefWidth(180);

        ToggleButton circleToggle=new ToggleButton();
        circleToggle.getStyleClass().add("circle-switch");
        circleToggle.setAccessibleText("Only show rides hosted by My Circle");
        Region knob=new Region();knob.setMinSize(16,16);knob.setMaxSize(16,16);
        knob.getStyleClass().add("switch-knob");circleToggle.setGraphic(knob);
        circleToggle.setSelected(circleOnly);
        ComboBox<CircleService.Tag> tags=new ComboBox<>();
        tags.getItems().add(new CircleService.Tag(0,"All tags"));tags.getItems().addAll(data.tags());
        tags.setValue(tags.getItems().stream().filter(t->Objects.equals(t.id(),tagId)).findFirst().orElse(tags.getItems().get(0)));
        tags.visibleProperty().bind(circleToggle.selectedProperty());
        tags.managedProperty().bind(tags.visibleProperty());
        tags.setPrefWidth(132);
        CheckBox available=new CheckBox("Open seats only");available.setSelected(availableOnly);

        int token=pageToken;long viewer=user.id();
        int[] revision={0};
        boolean[] resetting={false};
        Runnable refresh=()->{
            if(resetting[0])return;
            fromId=from.getValue()==null?null:from.getValue().id();
            toId=to.getValue()==null?null:to.getValue().id();
            transport="Any transport".equals(vehicle.getValue())?null:vehicle.getValue().toUpperCase(Locale.ROOT);
            searchDate=instant?null:date.getValue();
            if(searchDate==null)afterTime=null;
            circleOnly=circleToggle.isSelected();
            tagId=circleOnly && tags.getValue().id()!=0?tags.getValue().id():null;
            availableOnly=available.isSelected();
            int request=++revision[0];
            var filter=new RideService.SearchFilter(instant,searchDate,afterTime,fromId,toId,transport,availableOnly,circleOnly,tagId);
            load(()->searchData(viewer,filter),fresh->{
                if(token==pageToken && request==revision[0])renderDiscoveryResults(results,count,fresh,instant);
            });
        };
        for(ComboBox<?> box:List.of(from,to,vehicle,tags))box.setOnAction(e->refresh.run());
        date.setOnAction(e->refresh.run());
        available.setOnAction(e->refresh.run());
        circleToggle.setOnAction(e->refresh.run());
        within.setOnAction(e->{
            withinMinutes=within.getValue();
            if(updateWindow!=null)updateWindow.run();
        });
        Button clear=button("Reset","text-action",()->{
            resetting[0]=true;
            from.setValue(null);to.setValue(null);date.setValue(null);vehicle.setValue("Any transport");
            circleToggle.setSelected(false);tags.setValue(tags.getItems().get(0));available.setSelected(false);
            withinMinutes=0;within.setValue(0);afterTime=null;
            resetting[0]=false;refresh.run();
        });
        HBox options=row(icon("users",17),label("My Circle","field-label"),circleToggle,tags,available,space());
        if(!instant)options.getChildren().add(button("Time","text-action",()->extraFilters(refresh)));
        options.getChildren().add(clear);
        options.setSpacing(8);options.setMinHeight(32);
        VBox filters=card(fields,options);filters.getStyleClass().add("ride-filters");
        content.getChildren().setAll(stack(12,title,filters,results));
        renderDiscoveryResults(results,count,data,instant);
    }

    private void renderDiscoveryResults(VBox results,Label count,SearchData data,boolean instant) {
        countdowns.clear();updateWindow=null;
        displays=data.displays();
        TilePane grid=rideGrid();
        Set<Long> connected=new HashSet<>();
        for(var friend:data.friends())connected.add(friend.id());
        for(Ride ride:data.rides())grid.getChildren().add(rideCard(ride,connected.contains(ride.hostId())));
        VBox empty=card(label("No rides match these filters.","meta"));
        results.getChildren().setAll(grid,empty);
        // Reuse cards as departures enter the rolling window. No timer-driven SQL.
        Runnable applyWindow=()->{
            Instant now=Instant.now();
            Instant cutoff=now.plusSeconds(60L*withinMinutes);
            int matches=0;
            for(int i=0;i<data.rides().size();i++){
                Instant departure=data.rides().get(i).departure();
                boolean include=!instant || withinMinutes==0 ||
                        (departure.isAfter(now) && !departure.isAfter(cutoff));
                Node card=grid.getChildren().get(i);
                card.setManaged(include);card.setVisible(include);
                if(include)matches++;
            }
            grid.setManaged(matches>0);grid.setVisible(matches>0);
            empty.setManaged(matches==0);empty.setVisible(matches==0);
            count.setText(matches+(matches==1?" ride":" rides"));
        };
        applyWindow.run();
        if(instant)updateWindow=applyWindow;
    }
    private TilePane rideGrid() {
        TilePane grid = new TilePane();
        grid.setHgap(15);
        grid.setVgap(15);
        grid.setTileAlignment(Pos.TOP_LEFT);
        grid.setPrefColumns(2);
        grid.prefTileWidthProperty().bind(javafx.beans.binding.Bindings.when(content.widthProperty().lessThan(950))
                .then(content.widthProperty().subtract(64))
                .otherwise(content.widthProperty().subtract(79).divide(2)));
        grid.setMaxWidth(Double.MAX_VALUE);
        return grid;
    }
    private void extraFilters(Runnable refresh) {
        Dialog<ButtonType> dialog=new Dialog<>();style(dialog);dialog.initOwner(stage);dialog.setTitle("Departure time");
        ButtonType apply=new ButtonType("Apply",ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL,apply);
        TextField after=text("HH:mm");if(afterTime!=null)after.setText(afterTime.toString());
        Label error=label("","instant-error");
        dialog.getDialogPane().setContent(stack(8,field("Depart after",after),error));
        dialog.getDialogPane().lookupButton(apply).addEventFilter(javafx.event.ActionEvent.ACTION,e->{
            try {
                if(searchDate==null && !after.getText().isBlank()){
                    error.setText("Select a departure date first.");e.consume();return;
                }
                afterTime=after.getText().isBlank()?null:LocalTime.parse(after.getText().trim());
                refresh.run();
            }catch(java.time.format.DateTimeParseException ex){
                error.setText("Use HH:mm, for example 16:30.");e.consume();
            }
        });
        dialog.showAndWait();
    }
    private void cropCover(ImageView view,double ratio) {
        Image image=view.getImage();if(image==null)return;
        double width=image.getWidth(),height=image.getHeight();
        if(width<=0 || height<=0)return;
        double cropHeight=Math.min(height,width/ratio),cropWidth=Math.min(width,height*ratio);
        view.setViewport(new javafx.geometry.Rectangle2D((width-cropWidth)/2,(height-cropHeight)/2,cropWidth,cropHeight));
    }
    private String tripTitle(Ride ride) {
        return ride.title()==null || ride.title().isBlank()
                ?"" :ride.title();
    }
    private enum BannerMode { CARD, DETAIL, PREVIEW }
    private Label defaultTripBanner(StackPane frame,String title,BannerMode mode) {
        Canvas artwork=new Canvas();
        artwork.setManaged(false);
        artwork.setMouseTransparent(true);
        artwork.widthProperty().bind(frame.widthProperty());
        artwork.heightProperty().bind(frame.heightProperty());
        artwork.widthProperty().addListener((o,old,value)->drawTripArtwork(artwork));
        artwork.heightProperty().addListener((o,old,value)->drawTripArtwork(artwork));
        frame.getChildren().add(artwork);
        Label heading=label(title,"generated-banner-title");
        heading.setMinWidth(0);
        heading.setAlignment(Pos.CENTER);
        heading.setMaxWidth(Double.MAX_VALUE);
        heading.setTooltip(new Tooltip());heading.getTooltip().textProperty().bind(heading.textProperty());
        if(mode==BannerMode.DETAIL)heading.getStyleClass().add("detail-banner-title");
        if(mode==BannerMode.PREVIEW)heading.getStyleClass().add("preview-banner-title");
        VBox copy=stack(0,heading);
        copy.setAlignment(Pos.TOP_CENTER);
        copy.setMinWidth(0);
        copy.setMaxHeight(Region.USE_PREF_SIZE);
        copy.setPadding(new Insets(mode==BannerMode.DETAIL?22:mode==BannerMode.CARD?13:6,14,0,14));
        StackPane.setAlignment(copy,Pos.TOP_CENTER);
        frame.getChildren().add(copy);
        return heading;
    }
    private void drawTripArtwork(Canvas canvas) {
        double w=canvas.getWidth(),h=canvas.getHeight();
        if(w<=0 || h<=0)return;
        GraphicsContext g=canvas.getGraphicsContext2D();
        g.clearRect(0,0,w,h);
        g.setFill(new javafx.scene.paint.LinearGradient(0,0,w,h,false,javafx.scene.paint.CycleMethod.NO_CYCLE,
                new javafx.scene.paint.Stop(0,Color.web("#B4D6CD")),
                new javafx.scene.paint.Stop(.48,Color.web("#FAF6E9")),
                new javafx.scene.paint.Stop(1,Color.web("#CAE3D9"))));
        g.fillRect(0,0,w,h);
        // Mirrored, offset geometric fans leave the title area clear.
        for(int side=0;side<2;side++){
            g.save();
            if(side==1){g.translate(w,h*.15);g.scale(-1,1);}
            g.translate(0,h*.9);g.rotate(-32);
            g.setFill(Color.web("#24594F"));
            g.fillRoundRect(-h,-h*.53,h*1.65,h*1.5,h*.45,h*.45);
            g.setFill(Color.web("#49867B"));
            g.fillRoundRect(-h,-h*.34,h*1.95,h*1.4,h*.45,h*.45);
            g.setStroke(Color.web("#F8E2A8"));g.setLineWidth(1.2);
            for(int k=0;k<5;k++)g.strokeRoundRect(-h,-h*.25+k*5,h*2.12,h*1.3,h*.42,h*.42);
            g.restore();
        }
    }
    private ImageView fillCover(StackPane frame,Image image) {
        ImageView photo=new ImageView(image);
        photo.setManaged(false);
        photo.setPreserveRatio(false);
        photo.fitWidthProperty().bind(frame.widthProperty());
        photo.fitHeightProperty().bind(frame.heightProperty());
        frame.layoutBoundsProperty().addListener((o,old,bounds)->{
            if(bounds.getWidth()>0 && bounds.getHeight()>0)
                cropCover(photo,bounds.getWidth()/bounds.getHeight());
        });
        frame.getChildren().add(photo);
        return photo;
    }
    private StackPane tripBanner(VBox card,Ride ride,byte[] bytes) {
        StackPane banner=new StackPane();
        banner.setMinWidth(0);
        banner.setMinHeight(Region.USE_PREF_SIZE);
        banner.setMaxHeight(Region.USE_PREF_SIZE);
        banner.prefHeightProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                ()->Math.clamp((card.getWidth()-34)/3.5,140,175),card.widthProperty()));
        if(bytes==null)defaultTripBanner(banner,tripTitle(ride),BannerMode.CARD);
        else fillCover(banner,new Image(new java.io.ByteArrayInputStream(bytes)));
        // The clip fades both photos and fallback artwork into the card underneath.
        var mask=new javafx.scene.shape.Rectangle();
        mask.widthProperty().bind(banner.widthProperty());mask.heightProperty().bind(banner.heightProperty());
        mask.setArcWidth(24);mask.setArcHeight(24);
        mask.setFill(new javafx.scene.paint.LinearGradient(0,0,0,1,true,javafx.scene.paint.CycleMethod.NO_CYCLE,
                new javafx.scene.paint.Stop(.40,Color.WHITE),
                new javafx.scene.paint.Stop(.78,Color.rgb(255,255,255,.18)),
                new javafx.scene.paint.Stop(1,Color.TRANSPARENT)));
        banner.setClip(mask);
        return banner;
    }
    private VBox rideCard(Ride r,boolean known) { return rideCard(r,known,false); }
    private VBox rideCard(Ride r,boolean known,boolean journey) {
        boolean instantDiscovery=page.equals("Instant") && !journey;
        boolean trip=r.plannedTrip();
        VBox card=card(); card.setFillWidth(true); card.setMinWidth(0); card.setMaxWidth(Double.MAX_VALUE); GridPane.setHgrow(card,Priority.ALWAYS);
        if(instantDiscovery){card.getStyleClass().add("instant-card");card.setSpacing(8);card.setMaxHeight(Region.USE_PREF_SIZE);}
        if(journey){
            card.setSpacing(9);card.setMaxHeight(Region.USE_PREF_SIZE);
        }
        if(trip) {
            card.setSpacing(8);card.setMaxHeight(Region.USE_PREF_SIZE);
            byte[] cover=displays.containsKey(r.id())?displays.get(r.id()).cover():null;
            card.getStyleClass().add("trip-card");
            card.getChildren().add(tripBanner(card,r,cover));
        }
        Label kindText=label(trip?(r.returnDeparture()==null?"Trip":"Round trip"):"Instant");kindText.setStyle("-fx-text-fill:white;-fx-font-size:11px;-fx-font-weight:bold;");HBox kind=row(Art.icon(trip?"calendar":"zap",13,"#ffffff"),kindText);kind.getStyleClass().addAll("pill","pill-instant");
        Label departureCountdown=label("", "pill");
        departureCountdown.setVisible(false);departureCountdown.setManaged(false);
        if(r.status()==RideStatus.OPEN)countdowns.put(departureCountdown,r.departure());
        if(instantDiscovery){
            departureCountdown.getStyleClass().add("instant-countdown");
            departureCountdown.setManaged(true);
            departureCountdown.setMinHeight(26);departureCountdown.setPrefHeight(26);
        }
        HBox kicker=instantDiscovery?row(kind,departureCountdown,space()):row(kind,space(),departureCountdown);
        if(known) kicker.getChildren().add(label("In your Circle","pill","pill-green"));
        else if(!instantDiscovery && r.hostId()==user.id()) kicker.getChildren().add(label("Hosted by you","pill"));
        if(journey){
            String status="PENDING".equals(displays.get(r.id()).myStatus())?"Requested":switch(r.status()){
                case OPEN -> r.departure().isAfter(Instant.now())?"Upcoming":"Ready to depart";
                case IN_PROGRESS -> "In progress";
                default -> r.status().name().toLowerCase().replace('_',' ');
            };
            kicker.getChildren().add(label(status,"pill"));
        }
        // Pull the metadata over the fading banner without leaving a gap underneath.
        if(trip)VBox.setMargin(kicker,new Insets(-78,12,0,12));
        card.getChildren().add(kicker);
        if(trip && displays.containsKey(r.id()) && displays.get(r.id()).cover()!=null && r.title()!=null && !r.title().isBlank()){
            Label title=label(r.title(),"section-title");
            VBox.setMargin(title,new Insets(0,12,0,12));
            card.getChildren().add(title);
        }
        HBox vehicleBadge=row(Art.icon("car",15,"-rc-muted"),label(transportName(r.transport())));vehicleBadge.getStyleClass().addAll("vehicle",r.transport().equals("CNG")?"vehicle-cng":r.transport().equals("CAR")?"vehicle-car":"vehicle-microbus");
        HBox route=row(icon("pin",17),label(place(r.originId())+(r.returnDeparture()!=null?"  ⇄  ":"  →  ")+place(r.destinationId()),"route"),space(),vehicleBadge); route.getStyleClass().add("route-strip"); card.getChildren().add(route);
        card.getChildren().add(row(icon("clock",15),label((trip?"Outbound · ":"")+(r.departure().atZone(DHAKA).toLocalDate().equals(today())?dayTime(r.departure()):dateTime(r.departure())),"meta")));
        if(r.returnDeparture()!=null) card.getChildren().add(row(icon("calendar",15),label("Return · "+dateTime(r.returnDeparture()),"meta")));
        String hostName=hostName(r); card.getChildren().add(row(portrait(hostName,displays.containsKey(r.id())?displays.get(r.id()).hostPhoto():null,34),label(hostName,"field-label")));
        Pane seats;
        if(r.capacity()<=5) { HBox bar=new HBox(8);bar.setAlignment(Pos.CENTER);seats=bar; }
        else { FlowPane bar=new FlowPane(8,8);bar.setPrefWrapLength(510);bar.setAlignment(Pos.CENTER);seats=bar; }
        seats.setPadding(new Insets(9,0,7,0));
        for(int i=0;i<r.capacity();i++) { String type=i==0?"Host":i<r.confirmedCount()?"Joined":"Open"; VBox seat=seat(type); if(seats instanceof HBox) { seat.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(seat,Priority.ALWAYS); } else seat.setPrefWidth(52); seats.getChildren().add(seat); }
        card.getChildren().add(seats);
        boolean member=isMember(r); int count=Math.min(r.capacity(),r.confirmedCount()+(member?0:1));
        int saved=Fares.savingsPercent(count);
        VBox fare=stack(8); fare.getStyleClass().add("fare");
        HBox fareTop=row(coinTile(),stack(0,label(member?"Your current share":"Your share if accepted","meta"),row(label(share(r.estimatedPaisa(),count),"money"),label("/person","meta"))),space(),label(saved+"% ↓","savings"));
        if(r.hostId()==user.id())fareTop.getChildren().add(button(trip?"Details":"Manage",null,()->detail(r.id())));
        else {
            if(!instantDiscovery && (r.plannedTrip() || journey)) fareTop.getChildren().add(button("Details",null,()->detail(r.id())));
            if(!journey && r.status()==RideStatus.OPEN) {
                String status=displays.containsKey(r.id())?displays.get(r.id()).myStatus():null;
                Button join=button(member?"Joined":"PENDING".equals(status)?"Requested":Set.of("DECLINED","LEFT","REMOVED","CLOSED").contains(String.valueOf(status))?"Closed":"Join","primary",()->act(()->rides.request(r.id(),user.id())));
                if(instantDiscovery){
                    Label feedback=label("","instant-feedback");feedback.setWrapText(true);
                    feedback.managedProperty().bind(feedback.textProperty().isNotEmpty());
                    fare.getChildren().add(feedback);
                    join.setOnAction(e->requestInstant(r,join,feedback));
                    if("PENDING".equals(status))feedback.setText("Waiting for host approval.");
                }
                departureCountdown.setUserData(join);join.setDisable(!r.departure().isAfter(Instant.now()) || member || r.confirmedCount()>=r.capacity() || status!=null && !status.equals("WITHDRAWN"));fareTop.getChildren().add(join);
            }
        }
        StackPane track=new StackPane(); track.getStyleClass().add("track"); track.setMinHeight(5); track.setMaxHeight(5);
        Region fill=new Region(); fill.getStyleClass().add("track-fill");fill.setMaxWidth(Region.USE_PREF_SIZE); fill.setMaxHeight(5); fill.prefWidthProperty().bind(track.widthProperty().multiply(saved/100.0)); StackPane.setAlignment(fill,Pos.CENTER_LEFT);track.getChildren().add(fill);
        fare.getChildren().addAll(0,List.of(fareTop,track)); card.getChildren().add(fare);
        if(instantDiscovery && !"1".equals(System.getenv("RIDECIRCLE_REDUCED_MOTION"))){
            fill.setScaleX(0);
            ScaleTransition reveal=new ScaleTransition(Duration.millis(260),fill);
            reveal.setToX(1);reveal.play();
        }
        return card;
    }
    private VBox seat(String type) {
        Node symbol=Art.icon(type.equals("Open")?"userPlus":"seat-person",23,type.equals("Host")?"white":type.equals("Joined")?"-rc-primary":"-rc-muted");
        StackPane token=new StackPane(symbol); if(type.equals("Joined")){ StackPane check=new StackPane(Art.icon("seat-check",11,"-rc-primary"));check.getStyleClass().add("seat-check");check.setMinSize(15,15);check.setMaxSize(15,15);StackPane.setAlignment(check,Pos.BOTTOM_RIGHT);token.getChildren().add(check); } token.setMinSize(43,43);token.setMaxSize(43,43);token.getStyleClass().add("seat-"+type.toLowerCase());
        Label caption=label(type,"meta","seat-label-"+type.toLowerCase());VBox box=stack(4,token,caption);box.setAlignment(Pos.CENTER);return box;
    }
    private String place(long id) { return locations.stream().filter(p->p.id()==id).map(Places.Place::area).findFirst().orElse("Location"); }
    private String hostName(Ride r) { return displays.containsKey(r.id())?displays.get(r.id()).hostName():r.hostId()==user.id()?user.name():"Campus student"; }
    private boolean isMember(Ride r) { return displays.containsKey(r.id()) && "CONFIRMED".equals(displays.get(r.id()).myStatus()); }
    private void publishDialog(boolean trip) {
        int token=++pageToken; long viewer=user.id();
        load(()->circle.connections(viewer,null),friends->{if(token==pageToken)publishForm(trip,friends);});
    }
    private void publishForm(boolean trip,List<CircleService.Student> friends) {
        int token=++pageToken; countdowns.clear();updateWindow=null;
        crumb.setText(page+(trip?" / Plan a trip":" / Host ride"));

        ComboBox<Places.Place> from=placeChoice("Origin",null),to=placeChoice("Destination",null);
        TextField title=text("Trip title (required)"), meet=text("e.g. Main gate"), returnMeet=text("Return meeting point"), cost=text("Estimated total BDT");
        TextArea notes=new TextArea(); notes.setPromptText("Anything riders should know?"); notes.setPrefRowCount(2);
        DatePicker date=new DatePicker(trip?today().plusDays(1):today()); date.setDisable(!trip);
        TextField time=text("HH:mm"),duration=text("Minutes");LocalTime defaultTime=trip?LocalTime.of(9,0):LocalTime.now(DHAKA).plusMinutes(30);if(!trip && defaultTime.isBefore(LocalTime.now(DHAKA)))defaultTime=LocalTime.of(23,59);time.setText(defaultTime.format(DateTimeFormatter.ofPattern("HH:mm")));duration.setText("45");
        ComboBox<String> vehicle=new ComboBox<>();vehicle.getItems().addAll("CNG","CAR","MICROBUS");vehicle.setValue("CNG");
        Spinner<Integer> capacity=new Spinner<>(2,12,3);capacity.setEditable(true);
        CheckBox arranged=new CheckBox("Transport arranged");
        CheckBox round=new CheckBox("Round trip"); DatePicker retDate=new DatePicker(trip?today().plusDays(2):today());TextField retTime=text("HH:mm"),retDuration=text("Minutes");retTime.setText("18:00");retDuration.setText("45");
        VBox form=card(),right=card();



        List<CheckBox> inviteBoxes=new ArrayList<>();
        final byte[][] coverBytes={null}; final String[] coverMime={null};
        if(trip) form.getChildren().add(field("Title",title));
        form.getChildren().addAll(label("Route & departure","section-title"),
                row(field("From",from),field("To",to)),field("Meeting point",meet));
        if(trip)form.getChildren().add(field("Departure date",date));
        form.getChildren().add(row(field(trip?"Departure time":"Today at",time),field("Duration (min)",duration)));
        Label quote=label("Enter a fare to see each rider’s share","meta");
        Runnable previewFare=()->{
            try {
                long amount=new java.math.BigDecimal(cost.getText().trim()).movePointRight(2).longValueExact();
                quote.setText(amount>0?share(amount,capacity.getValue())+" per person at full capacity":"Enter a positive fare");
            } catch(ArithmeticException | NumberFormatException invalid){quote.setText("Enter a fare with up to two decimal places");}
        };
        cost.textProperty().addListener(o->previewFare.run());
        capacity.valueProperty().addListener(o->previewFare.run());
        right.getChildren().addAll(label("Transport & fare","section-title"),row(field("Vehicle",vehicle),field("Seats including you",capacity)),
                field("Estimated total (BDT)",cost),quote,arranged,field("Notes · optional",notes));
        VBox returnFields=stack(10,row(field("Return date",retDate),field("Return time",retTime)),row(field("Return duration",retDuration),field("Return meeting point",returnMeet)));
        if(trip) { form.getChildren().add(round); round.setOnAction(e->{if(round.isSelected())form.getChildren().add(returnFields);else form.getChildren().remove(returnFields);});
            StackPane preview=new StackPane();
            preview.setMinHeight(Region.USE_PREF_SIZE);
            preview.setMaxHeight(Region.USE_PREF_SIZE);
            preview.prefHeightProperty().bind(preview.widthProperty().divide(5.0));
            Label previewTitle=defaultTripBanner(preview,"Your trip title",BannerMode.PREVIEW);
            title.textProperty().addListener((o,old,value)->previewTitle.setText(value.isBlank()?"Your trip title":value.trim()));
            ImageView previewImage=fillCover(preview,null);
            previewTitle.getParent().visibleProperty().bind(previewImage.imageProperty().isNull());
            javafx.scene.shape.Rectangle previewClip=new javafx.scene.shape.Rectangle();
            previewClip.widthProperty().bind(preview.widthProperty());previewClip.heightProperty().bind(preview.heightProperty());
            previewClip.setArcWidth(24);previewClip.setArcHeight(24);preview.setClip(previewClip);
            Button choose=button("Choose cover image",null,()->{ FileChooser chooser=new FileChooser();chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JPEG or PNG","*.jpg","*.jpeg","*.png"));File file=chooser.showOpenDialog(stage);if(file!=null)try { coverBytes[0]=Files.readAllBytes(file.toPath());coverMime[0]=file.getName().toLowerCase().endsWith(".png")?"image/png":"image/jpeg";previewImage.setImage(new Image(file.toURI().toString()));if(preview.getWidth()>0 && preview.getHeight()>0)cropCover(previewImage,preview.getWidth()/preview.getHeight()); }catch(Exception ex){error(ex);} });
            Button remove=button("Remove cover",null,()->{coverBytes[0]=null;coverMime[0]=null;previewImage.setImage(null);});
            remove.disableProperty().bind(previewImage.imageProperty().isNull());
            right.getChildren().addAll(field("Cover image",preview),row(choose,remove));
        }
        if(!friends.isEmpty()){
            FlowPane people=new FlowPane(14,10);
            for(var friend:friends){
                CheckBox check=new CheckBox(friend.name());check.setUserData(friend.id());
                inviteBoxes.add(check);people.getChildren().add(check);
            }
            right.getChildren().addAll(label("Invite from My Circle","section-title"),people);
        }

        Label validation=label("","form-error");validation.setWrapText(true);validation.setMaxWidth(640);validation.setVisible(false);validation.setManaged(false);
        Button cancel=button("Cancel",null,()->show(page));
        Button publish=button(trip?"Publish trip":"Publish ride","primary",()->{});
        HBox columns=row(form,right);columns.setAlignment(Pos.TOP_LEFT);
        for(VBox column:List.of(form,right)){
            column.setMinWidth(0);column.setPrefWidth(400);column.setMaxHeight(Region.USE_PREF_SIZE);
            HBox.setHgrow(column,Priority.ALWAYS);
        }
        content.getChildren().setAll(row(label(trip?"Plan a trip":"Host an Instant ride","heading"),space(),cancel,publish),validation,columns);
        workspaceScroll.setVvalue(0);


        publish.addEventFilter(javafx.event.ActionEvent.ACTION,e->{
            e.consume();
            validation.setVisible(false);validation.setManaged(false);
            try {
                capacity.commitValue();
                if(trip && title.getText().isBlank()) {title.requestFocus();throw new IllegalArgumentException("Enter a trip title.");}
                if(date.getValue()==null || (trip && round.isSelected() && retDate.getValue()==null)) throw new IllegalArgumentException("Choose a departure date.");
                if(from.getValue()!=null && from.getValue().equals(to.getValue()))throw new IllegalArgumentException("Choose a different destination.");
                if(from.getValue()==null||to.getValue()==null) throw new IllegalArgumentException("Choose both locations.");
                Instant departure=date.getValue().atTime(LocalTime.parse(time.getText().trim())).atZone(DHAKA).toInstant();
                Instant returnDeparture=trip&&round.isSelected()?retDate.getValue().atTime(LocalTime.parse(retTime.getText().trim())).atZone(DHAKA).toInstant():null;
                if(!departure.isAfter(Instant.now())) {
                    time.requestFocus();
                    throw new IllegalArgumentException("Choose a departure time later than now.");
                }
                LocalDate departureDay=departure.atZone(DHAKA).toLocalDate();
                if(trip ? !departureDay.isAfter(today()) || departureDay.isAfter(today().plusDays(30)) : !departureDay.equals(today()))
                    throw new IllegalArgumentException(trip?"Choose a departure date within the next 30 days.":"Instant rides must depart today.");
                if(returnDeparture!=null && retDate.getValue().isAfter(today().plusDays(30)))
                    throw new IllegalArgumentException("Return within the next 30 days.");
                if(returnDeparture!=null && !returnDeparture.isAfter(departure.plusSeconds(60L*Integer.parseInt(duration.getText().trim())))) {
                    retTime.requestFocus();
                    throw new IllegalArgumentException("Return departure must be after outbound arrival.");
                }
                RideDraft draft=new RideDraft(UUID.randomUUID().toString(),from.getValue().id(),to.getValue().id(),trip?title.getText().trim():null,departure,Integer.parseInt(duration.getText().trim()),returnDeparture,returnDeparture==null?null:Integer.parseInt(retDuration.getText().trim()),meet.getText().trim(),returnDeparture==null?null:returnMeet.getText().trim(),vehicle.getValue(),capacity.getValue(),new java.math.BigDecimal(cost.getText().trim()).movePointRight(2).longValueExact(),notes.getText().trim(),arranged.isSelected(),trip,coverBytes[0],coverMime[0],inviteBoxes.stream().filter(CheckBox::isSelected).map(c->(Long)c.getUserData()).toList());
                publish.setDisable(true);
                publish.setText("Publishing…");cancel.setDisable(true);
                long hostId=user.id();


                work.submit(() -> {
                    try {
                        rides.publish(hostId,draft);
                        Platform.runLater(() -> {
                            publish.setDisable(false);
                            if(token!=pageToken)return;
                            journeyTab="Upcoming";journeyType="All";
                            show("My Journeys");
                            toast("Your ride is published.");
                        });
                    } catch (Exception failure) {
                        Platform.runLater(() -> {
                            publish.setDisable(false);publish.setText(trip?"Publish trip":"Publish ride");
                            cancel.setDisable(false);
                            validation.setText(errorMessage(failure));validation.setVisible(true);validation.setManaged(true);
                        });
                    }
                });
            } catch(Exception x) {
                validation.setText(errorMessage(x));validation.setVisible(true);validation.setManaged(true);
            }
        });
    }
    private void detail(long id) {
        int token=pageToken;long viewer=user.id();
        load(()->{
            Ride ride=rides.get(id);
            var display=displayService.forRides(List.of(ride),viewer).get(id);
            String status=display.myStatus();
            boolean participant=ride.hostId()==viewer || "CONFIRMED".equals(status);
            return new DetailData(ride,participant?rides.participants(id,viewer):List.of(),
                    ride.hostId()==viewer?rides.invitations(viewer,true):List.of(),status,display,
                    participant?rides.visibleContacts(id,viewer):Map.of(),
                    participant && ride.status()==RideStatus.COMPLETED && ride.actualPaisa()!=null
                            ?rides.completedFareShares(id,viewer):Map.of());
        },data->{if(token==pageToken)detailPage(data);});
    }
    private record DetailData(Ride ride,List<RideService.Participant> people,List<RideService.Invitation> sent,String myStatus,RideDisplayService.Display display,Map<Long,String> contacts,Map<Long,Long> finalShares) {}
    private HBox participantIdentity(RideService.Participant person,String sharedPhone) {
        VBox identity=stack(3,label(person.name()+" · "+person.status(),"field-label"),
                label("ID "+person.studentId(),"meta"),label(person.email(),"meta"));
        if(sharedPhone!=null && !sharedPhone.isBlank())identity.getChildren().add(label("Phone: "+sharedPhone,"meta"));
        identity.setMinWidth(0);
        return row(portrait(person.name(),person.photo(),38),identity);
    }
    private void participantProfile(RideService.Participant person) {
        Dialog<ButtonType> dialog=new Dialog<>();style(dialog);dialog.initOwner(stage);
        dialog.setTitle("Student profile");dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        VBox identity=stack(5,label(person.name(),"section-title"),label(person.status(),"pill"));
        VBox details=stack(14,row(portrait(person.name(),person.photo(),88),identity),
                field("Student ID",label(person.studentId(),"field-label")),
                field("Email",label(person.email(),"field-label")),
                field("Phone",label(displayValue(person.phone()),"field-label")),
                field("Department",label(displayValue(person.department()),"field-label")),
                row(field("Intake",label(displayValue(person.intake()),"field-label")),
                        field("Section",label(displayValue(person.section()),"field-label"))));
        details.setPadding(new Insets(14));details.setMinWidth(420);
        dialog.getDialogPane().setContent(details);dialog.showAndWait();
    }
    private void detailPage(DetailData d) {
        Ride r=d.ride(); if(r==null) return;
        if(r.plannedTrip()) { tripDetailPage(d); return; }
        Dialog<ButtonType> dialog=new Dialog<>();style(dialog);dialog.initOwner(stage);dialog.setTitle(r.plannedTrip()?"Trip details":"Ride details");dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        VBox body=stack(14);body.setPadding(new Insets(8));
        body.getChildren().add(row(portrait(d.display().hostName(),d.display().hostPhoto(),36),label("Hosted by "+d.display().hostName(),"meta")));
        body.getChildren().addAll(label(place(r.originId())+" → "+place(r.destinationId()),"heading"),
                row(icon("clock",16),label(dateTime(r.departure()),"field-label"),space(),label(transportName(r.transport()),"vehicle")),
                row(icon("pin",16),label(r.meetingPoint()),space(),label("Total "+money(r.estimatedPaisa()),"field-label")));
        if(r.notes()!=null && !r.notes().isBlank())body.getChildren().add(label(r.notes(),"sub"));
        body.getChildren().add(label("Participants","section-title"));
        HBox seatRow=new HBox(8);seatRow.setAlignment(Pos.CENTER);for(int i=0;i<r.capacity();i++){VBox seat=seat(i==0?"Host":i<r.confirmedCount()?"Joined":"Open");seat.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(seat,Priority.ALWAYS);seatRow.getChildren().add(seat);}body.getChildren().add(seatRow);
        int fareCount=Math.min(r.capacity(),r.confirmedCount()+("CONFIRMED".equals(d.myStatus())?0:1));VBox farePanel=card(row(coinTile(),stack(3,label("Your estimated share","meta"),label(share(r.estimatedPaisa(),fareCount)+" /person","money")),space(),label(Fares.savingsPercent(fareCount)+"% ↓","savings")));farePanel.getStyleClass().add("fare");body.getChildren().add(farePanel);
        if(r.status()==RideStatus.COMPLETED && d.finalShares().containsKey(user.id()))body.getChildren().add(label("Your final share: "+money(d.finalShares().get(user.id())),"money"));
        for(var p:d.people()) {
            HBox line=row(participantIdentity(p,d.contacts().get(p.userId())),space());
            if(r.hostId()==user.id() && p.userId()!=user.id())line.getChildren().add(button("View profile",null,()->participantProfile(p)));
            if(r.hostId()==user.id() && p.status().equals("PENDING")) line.getChildren().addAll(button("Decline",null,()->{dialog.close();act(()->rides.respondRequest(r.id(),user.id(),p.userId(),false));}),button("Approve","primary",()->{dialog.close();act(()->rides.respondRequest(r.id(),user.id(),p.userId(),true));}));
            if(r.hostId()==user.id() && p.status().equals("CONFIRMED") && p.userId()!=user.id()) line.getChildren().add(button("Remove","danger",()->{dialog.close();act(()->rides.leaveOrRemove(r.id(),user.id(),p.userId(),"Removed by host"));}));
            body.getChildren().add(line);
        }
        if(r.hostId()==user.id())for(var invite:d.sent())if(invite.rideId()==r.id() && invite.status().equals("PENDING"))body.getChildren().add(row(label("Invitation to student #"+invite.recipientId(),"meta"),space(),button("Revoke",null,()->{dialog.close();act(()->rides.revokeInvitation(invite.id(),user.id()));})));
        HBox actions=row();
        if(r.status()==RideStatus.OPEN) {
            boolean recruiting=r.departure().isAfter(Instant.now());
            if(r.hostId()==user.id()) {
                if(recruiting)actions.getChildren().add(button("Invite",null,()->{dialog.close();inviteDialog(r);}));
                if(!recruiting)actions.getChildren().add(button("Start","primary",()->{dialog.close();act(()->rides.start(r.id(),user.id()));}));
                actions.getChildren().add(button("Cancel","danger",()->{confirm("Cancel ride","This cancels the ride for everyone.",()->{dialog.close();act(()->rides.cancel(r.id(),user.id()));});}));
            } else if(recruiting) {
                boolean confirmed="CONFIRMED".equals(d.myStatus()),pending="PENDING".equals(d.myStatus());
                if(confirmed)actions.getChildren().addAll(button("Leave ride","danger",()->{dialog.close();act(()->rides.leaveOrRemove(r.id(),user.id(),user.id(),"Left ride"));}),button("Contact sharing",null,()->{dialog.close();contactDialog(r,d.people().stream().anyMatch(p->p.userId()==user.id()&&p.contactOptIn()));}));
                else if(pending)actions.getChildren().add(button("Withdraw request",null,()->{dialog.close();act(()->rides.withdraw(r.id(),user.id()));}));
                else if(r.confirmedCount()>=r.capacity())actions.getChildren().add(label("Ride is full.","meta"));
                else if(d.myStatus()==null||d.myStatus().equals("WITHDRAWN"))actions.getChildren().add(button("Request to join","primary",()->{dialog.close();act(()->rides.request(r.id(),user.id()));}));
                else actions.getChildren().add(label("Ask the host for a new invitation.","meta"));
            } else actions.getChildren().add(label("Recruitment is closed.","meta"));
        } else if(r.status()==RideStatus.IN_PROGRESS && r.hostId()==user.id()) {
            if(r.returnDeparture()!=null) {
                if(r.outboundFinished()==null) actions.getChildren().add(button("Finish outbound","primary",()->{dialog.close();act(()->rides.finishOutbound(r.id(),user.id()));}));
                else if(r.returnFinished()==null) actions.getChildren().add(button("Finish return","primary",()->{dialog.close();act(()->rides.finishReturn(r.id(),user.id()));}));
            }
            actions.getChildren().add(button("Complete",null,()->{dialog.close();actualFareDialog(r);}));
            actions.getChildren().add(button("Cancel","danger",()->{confirm("Cancel ride","This cancels the ride for everyone.",()->{dialog.close();act(()->rides.cancel(r.id(),user.id()));});}));
        }
        body.getChildren().add(actions);
        ScrollPane sc=new ScrollPane(body);sc.setFitToWidth(true);smoothScroll(sc);sc.setPrefViewportWidth(690);sc.setPrefViewportHeight(600);dialog.getDialogPane().setContent(sc);dialog.showAndWait();
    }
    private void tripDetailPage(DetailData d) {
        Ride r=d.ride();if(workspaceScroll!=null)workspaceScroll.setVvalue(0);content.getChildren().clear();double horizontal=stage.getWidth()<1100?32:56;content.setPadding(new Insets(30,horizontal,48,horizontal));crumb.setText(page+" / Details");
        countdowns.clear();updateWindow=null;
        VBox header=card();header.setPadding(Insets.EMPTY);
        StackPane cover=new StackPane();
        cover.setMinWidth(0);
        cover.setMinHeight(Region.USE_PREF_SIZE);
        cover.setMaxHeight(Region.USE_PREF_SIZE);
        cover.prefHeightProperty().bind(header.widthProperty().divide(5.0));
        byte[] bytes=d.display().cover();
        if(bytes==null) {
            defaultTripBanner(cover,tripTitle(r),BannerMode.DETAIL);
        } else fillCover(cover,new Image(new java.io.ByteArrayInputStream(bytes)));
        javafx.scene.shape.Rectangle clip=new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(cover.widthProperty());clip.heightProperty().bind(cover.heightProperty());
        clip.setArcWidth(30);clip.setArcHeight(30);cover.setClip(clip);
        header.getChildren().add(cover);
        HBox controls=row(button("← Back to "+page,null,()->show(page)),space());
        if(r.hostId()==user.id() && r.status()==RideStatus.OPEN && r.departure().isAfter(Instant.now())){
            controls.getChildren().add(button(bytes==null?"Add cover":"Change cover",null,()->coverDialog(r)));
            if(bytes!=null)controls.getChildren().add(button("Remove cover",null,()->
                    confirm("Remove cover","Remove the image from this trip?",()->saveCoverRemoval(r.id()))));
        }
        content.getChildren().add(controls);
        VBox text=stack(10,label(dateTime(r.departure())+(r.returnDeparture()==null?" · One-way trip":" · Round trip"),"eyebrow"));
        if(bytes!=null && r.title()!=null && !r.title().isBlank()){
            Label title=label(r.title(),"heading");title.setWrapText(true);
            text.getChildren().add(title);
        }
        text.getChildren().addAll(label(place(r.originId())+(r.returnDeparture()==null?" → ":" ⇄ ")+place(r.destinationId()),"section-title"),
                row(portrait(d.display().hostName(),d.display().hostPhoto(),36),label("Hosted by "+d.display().hostName(),"field-label"),space(),label(transportName(r.transport()),"vehicle")));
        text.setPadding(new Insets(12,22,20,22));header.getChildren().add(text);content.getChildren().add(header);
        VBox left=stack(15);left.setMinWidth(0);
        VBox schedule=card(label("Journey schedule","section-title"),row(icon("arrow",21),stack(4,label("OUTBOUND","eyebrow"),label(place(r.originId())+" → "+place(r.destinationId()),"field-label"),label(dateTime(r.departure()),"meta"),label("Meeting point: "+r.meetingPoint(),"meta"))));
        if(r.returnDeparture()!=null) schedule.getChildren().add(row(icon("calendar",21),stack(4,label("RETURN","eyebrow"),label(place(r.destinationId())+" → "+place(r.originId()),"field-label"),label(dateTime(r.returnDeparture()),"meta"),label("Meeting point: "+r.returnMeetingPoint(),"meta"))));
        left.getChildren().add(schedule);
        if(r.notes()!=null && !r.notes().isBlank())left.getChildren().add(card(label("About this trip","section-title"),label(r.notes(),"sub")));
        VBox participants=card(label("Participants","section-title"));
        for(var p:d.people()) {HBox line=row(participantIdentity(p,d.contacts().get(p.userId())),space());
            if(r.hostId()==user.id() && p.userId()!=user.id())line.getChildren().add(button("View profile",null,()->participantProfile(p)));
            if(r.hostId()==user.id()&&p.status().equals("PENDING"))line.getChildren().addAll(button("Decline",null,()->act(()->rides.respondRequest(r.id(),user.id(),p.userId(),false))),button("Approve","primary",()->act(()->rides.respondRequest(r.id(),user.id(),p.userId(),true))));
            if(r.hostId()==user.id()&&p.status().equals("CONFIRMED")&&p.userId()!=user.id())line.getChildren().add(button("Remove","danger",()->act(()->rides.leaveOrRemove(r.id(),user.id(),p.userId(),"Removed by host"))));
            participants.getChildren().add(line);}
        if(d.people().isEmpty())participants.getChildren().add(label(r.confirmedCount()+" confirmed participants","meta"));
        if(r.hostId()==user.id())for(var invite:d.sent())if(invite.rideId()==r.id() && invite.status().equals("PENDING"))participants.getChildren().add(row(label("Invitation to student #"+invite.recipientId(),"meta"),space(),button("Revoke",null,()->act(()->rides.revokeInvitation(invite.id(),user.id())))));
        left.getChildren().add(participants);
        VBox right=card(row(label("Shared fare","section-title"),space(),label("Estimated","pill","pill-green")),row(label("Total transportation cost","meta"),space(),label(money(r.estimatedPaisa()),"field-label")));
        right.setMinWidth(0);right.setPadding(new Insets(21));
        FlowPane seatTiles=new FlowPane(8,8);seatTiles.setAlignment(Pos.CENTER);seatTiles.setPadding(new Insets(10,0,10,0));
        for(int i=0;i<r.capacity();i++){VBox tile=seat(i==0?"Host":i<r.confirmedCount()?"Joined":"Open");tile.setPrefWidth(58);seatTiles.getChildren().add(tile);}right.getChildren().add(seatTiles);
        boolean member="CONFIRMED".equals(d.myStatus());int count=Math.min(r.capacity(),r.confirmedCount()+(member?0:1));int saved=Fares.savingsPercent(count);
        VBox fare=stack(9,row(coinTile(),stack(1,label(member?"Current share":"Your share if accepted","meta"),row(label(share(r.estimatedPaisa(),count),"money"),label("/person","meta"))),space(),label(saved+"% ↓","savings")));fare.getStyleClass().add("fare");
        StackPane track=new StackPane();track.getStyleClass().add("track");track.setMinHeight(5);track.setMaxHeight(5);Region fill=new Region();fill.getStyleClass().add("track-fill");fill.setMaxWidth(Region.USE_PREF_SIZE);fill.prefWidthProperty().bind(track.widthProperty().multiply(saved/100.0));StackPane.setAlignment(fill,Pos.CENTER_LEFT);track.getChildren().add(fill);fare.getChildren().add(track);right.getChildren().add(fare);right.getChildren().add(label("Fare may change as participants join or leave.","meta"));
        if(r.status()==RideStatus.COMPLETED && d.finalShares().containsKey(user.id()))right.getChildren().add(label("Your final share: "+money(d.finalShares().get(user.id())),"money"));
        if(r.status()==RideStatus.OPEN) {
            boolean recruiting=r.departure().isAfter(Instant.now());
            if(r.hostId()==user.id()) {
                if(recruiting)right.getChildren().addAll(button("Invite from My Circle","primary",()->inviteDialog(r)),button("Edit trip",null,()->editDialog(r)));
                if(!recruiting)right.getChildren().add(button("Start journey","primary",()->act(()->rides.start(r.id(),user.id()))));
                right.getChildren().add(button("Cancel ride","danger",()->confirm("Cancel ride","This will cancel the journey for all participants.",()->act(()->rides.cancel(r.id(),user.id())))));
            } else if(recruiting) {
                if(member)right.getChildren().addAll(button("Leave ride","danger",()->act(()->rides.leaveOrRemove(r.id(),user.id(),user.id(),"Left ride"))),button("Contact sharing",null,()->contactDialog(r,d.people().stream().anyMatch(p->p.userId()==user.id() && p.contactOptIn()))));
                else if("PENDING".equals(d.myStatus()))right.getChildren().add(button("Withdraw request",null,()->act(()->rides.withdraw(r.id(),user.id()))));
                else if(r.confirmedCount()>=r.capacity())right.getChildren().add(label("Trip is full.","meta"));
                else if(d.myStatus()==null || d.myStatus().equals("WITHDRAWN")){Button join=button("Request to join","primary",()->act(()->rides.request(r.id(),user.id())));join.setMaxWidth(Double.MAX_VALUE);right.getChildren().add(join);}
                else right.getChildren().add(label("Ask the host for a new invitation.","meta"));
            } else right.getChildren().add(label("Recruitment is closed.","meta"));
        }
        if(r.status()==RideStatus.IN_PROGRESS&&r.hostId()==user.id()) {
            if(r.returnDeparture()!=null) {
                if(r.outboundFinished()==null)right.getChildren().add(button("Finish outbound","primary",()->act(()->rides.finishOutbound(r.id(),user.id()))));
                else if(r.returnFinished()==null)right.getChildren().add(button("Finish return","primary",()->act(()->rides.finishReturn(r.id(),user.id()))));
            }
            right.getChildren().addAll(button("Complete journey","primary",()->actualFareDialog(r)),button("Cancel","danger",()->confirm("Cancel ride","This will cancel the journey for all participants.",()->act(()->rides.cancel(r.id(),user.id())))));
        }
        content.getChildren().add(responsiveColumns(left,right));
    }
    private GridPane responsiveColumns(VBox left,VBox right) {
        GridPane grid=new GridPane();
        grid.setMinWidth(0);
        grid.setHgap(16);grid.setVgap(16);
        for(VBox panel:List.of(left,right)){
            panel.setMinWidth(0);
            panel.setMaxHeight(Region.USE_PREF_SIZE);
            GridPane.setValignment(panel,VPos.TOP);
        }
        grid.add(left,0,0);grid.add(right,1,0);
        var compact=grid.widthProperty().lessThan(920);
        Runnable layout=()->{
            ColumnConstraints first=new ColumnConstraints();
            first.setPercentWidth(compact.get()?100:55);
            grid.getColumnConstraints().setAll(first);
            if(!compact.get()){
                ColumnConstraints second=new ColumnConstraints();
                second.setPercentWidth(45);
                grid.getColumnConstraints().add(second);
            }
            GridPane.setConstraints(right,compact.get()?0:1,compact.get()?1:0);
            GridPane.setValignment(right,VPos.TOP);
        };
        compact.addListener((o,old,value)->layout.run());
        layout.run();
        return grid;
    }
    private void saveCoverRemoval(long id) {
        int token=pageToken;
        long host=user.id();
        load(()->{rides.setCover(id,host,null,null);return true;},done->{if(token==pageToken)detail(id);});
    }
    private void coverDialog(Ride r) {
        FileChooser chooser=new FileChooser();chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JPEG or PNG","*.jpg","*.jpeg","*.png"));File file=chooser.showOpenDialog(stage);
        int token=pageToken;
        if(file!=null) {String mime=file.getName().toLowerCase().endsWith(".png")?"image/png":"image/jpeg";long uid=user.id();load(()->{try{rides.setCover(r.id(),uid,Files.readAllBytes(file.toPath()),mime);return true;}catch(java.io.IOException ex){throw new IllegalStateException(ex);}},done->{if(token==pageToken)detail(r.id());});}
    }
    private void actualFareDialog(Ride r) {
        TextInputDialog d=new TextInputDialog();style(d);d.initOwner(stage);d.setTitle("Complete journey");d.setHeaderText("Actual total fare in BDT (optional)");d.setContentText("Fare:");
        d.showAndWait().ifPresent(s->act(()->rides.finish(r.id(),user.id(),s.isBlank()?null:new java.math.BigDecimal(s).movePointRight(2).longValueExact())));
    }
    private void contactDialog(Ride r,boolean currentlyShared) {
        ChoiceDialog<String> d=new ChoiceDialog<>(currentlyShared?"Share with confirmed riders":"Keep private","Keep private","Share with confirmed riders");style(d);d.initOwner(stage);d.setTitle("Contact privacy");d.setHeaderText("Contact sharing for this ride");
        d.showAndWait().ifPresent(s->act(()->rides.contactOptIn(r.id(),user.id(),s.startsWith("Share"))));
    }
    private void inviteDialog(Ride r) {
        load(()->circle.connections(user.id(),null),friends->{
            ChoiceDialog<CircleService.Student> d=new ChoiceDialog<>(null,friends);style(d);d.initOwner(stage);d.setTitle("Invite from My Circle");d.setHeaderText("Invite from My Circle");d.setContentText("Connection");
            ((Button)d.getDialogPane().lookupButton(ButtonType.OK)).setText("Send invitation");
            d.showAndWait().ifPresent(friend->act(()->rides.invite(r.id(),user.id(),friend.id())));
        });
    }
    private void editDialog(Ride r) {
        Dialog<ButtonType> d=new Dialog<>();style(d);d.initOwner(stage);d.setTitle("Edit ride");ButtonType save=new ButtonType("Save",ButtonBar.ButtonData.OK_DONE);d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL,save);
        TextField notes=text("Notes"),cost=text("BDT"),meeting=text("Meeting point"),returnMeeting=text("Return meeting point");notes.setText(r.notes());cost.setText(java.math.BigDecimal.valueOf(r.estimatedPaisa(),2).toPlainString());meeting.setText(r.meetingPoint());returnMeeting.setText(r.returnMeetingPoint());
        ComboBox<String> vehicle=new ComboBox<>();vehicle.getItems().addAll("CNG","CAR","MICROBUS");vehicle.setValue(r.transport());Spinner<Integer> capacity=new Spinner<>(2,12,r.capacity());CheckBox arranged=new CheckBox("Transport arranged");arranged.setSelected(r.transportArranged());
        VBox form=stack(10,field("Notes",notes),field("Estimated total BDT",cost),field("Meeting point",meeting),field("Transport",vehicle),field("Capacity",capacity),arranged);if(r.returnDeparture()!=null)form.getChildren().add(field("Return meeting point",returnMeeting));d.getDialogPane().setContent(form);
        d.showAndWait().filter(x->x==save).ifPresent(x->{String updatedNotes=notes.getText(),updatedVehicle=vehicle.getValue(),updatedCost=cost.getText(),updatedMeeting=meeting.getText(),updatedReturnMeeting=r.returnDeparture()==null?null:returnMeeting.getText();int updatedCapacity=capacity.getValue();boolean transportReady=arranged.isSelected();act(()->rides.edit(r.id(),user.id(),updatedNotes,updatedVehicle,updatedCapacity,new java.math.BigDecimal(updatedCost).movePointRight(2).longValueExact(),updatedMeeting,updatedReturnMeeting,transportReady));});
    }
    private void home(HomeData d) {
        displays=d.displays();content.getChildren().clear();
        HBox welcome=row(stack(6,label("Welcome back, "+user.name(),"heading"),
                label(today().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),"meta")),space(),
                button("Find a ride","primary",()->show("Instant")),button("Plan a trip",null,()->publishDialog(true)));
        welcome.getStyleClass().add("card");
        content.getChildren().add(welcome);
        VBox left=stack(12,row(label("Rides from your Circle","section-title"),space(),button("See all →",null,()->show("Instant"))));
        if(d.circleRides().isEmpty())left.getChildren().add(card(label("No upcoming rides from your Circle yet.","meta")));
        else left.getChildren().add(rideCard(d.circleRides().get(0),true));
        VBox activity=card();
        Ride upcoming=d.journeys().stream().filter(r->r.status()==RideStatus.OPEN&&r.departure().isAfter(Instant.now())).findFirst().orElse(null);
        if(upcoming!=null)activity.getChildren().add(row(icon("calendar",20),stack(3,label(upcoming.hostId()==user.id()?"Upcoming hosted trip":"Upcoming shared journey","field-label"),label(place(upcoming.originId())+" → "+place(upcoming.destinationId())+" · "+dateTime(upcoming.departure()),"meta")),space(),button("View",null,()->detail(upcoming.id()))));
        long invites=d.invitations();
        activity.getChildren().add(row(icon("mail",20),stack(3,label(invites+" ride invitation"+(invites==1?"":"s"),"field-label"),label("From your Circle","meta")),space(),button("Inbox",null,()->show("Notifications"))));
        activity.getChildren().add(row(icon("users",20),stack(3,label(d.connections()+" connections","field-label"),label("Your private travel network","meta")),space(),button("View",null,()->show("My Circle"))));
        VBox right=stack(12,label("Your activity","section-title"),activity);
        content.getChildren().add(responsiveColumns(left,right));
    }
    private void journeys(JourneyData data) {
        displays=data.displays();content.getChildren().clear();content.getChildren().add(heading("My Journeys","Manage your hosted rides, joined journeys and requests.",null));
        HBox tabs=row();tabs.getStyleClass().add("tabs");for(String tab:List.of("Upcoming","Requests","History")) {Button button=button(tab,null,()->{journeyTab=tab;countdowns.clear();updateWindow=null;journeys(data);});if(tab.equals(journeyTab))button.getStyleClass().add("tab-active");tabs.getChildren().add(button);}content.getChildren().add(tabs);
        HBox types=row(label("Type","field-label"));
        for(String type:List.of("All","Trips","Instants"))
            types.getChildren().add(button(type,type.equals(journeyType)?"primary":null,()->{journeyType=type;countdowns.clear();updateWindow=null;journeys(data);}));
        content.getChildren().add(types);
        List<Ride> shown=data.rides().stream()
                .filter(r->switch(journeyTab) {case "History"->r.status().isTerminal();case "Requests"->r.status()==RideStatus.OPEN && "PENDING".equals(displays.get(r.id()).myStatus());default->(r.status()==RideStatus.OPEN||r.status()==RideStatus.IN_PROGRESS) && !"PENDING".equals(displays.get(r.id()).myStatus());})
                .filter(r->switch(journeyType) {case "Trips"->r.plannedTrip();case "Instants"->!r.plannedTrip();default->true;})
                .toList();
        if(shown.isEmpty()) {content.getChildren().add(card(label("No journeys in this section yet.","meta")));return;}
        TilePane grid=rideGrid();for(Ride ride:shown)grid.getChildren().add(rideCard(ride,false,true));content.getChildren().add(grid);
    }
    private String circleQuery="";
    private Long circleTag;
    private void circlePage(CircleData data) {
        HBox tabs=row();
        tabs.getStyleClass().add("tabs");
        long incoming=data.requests().stream().filter(CircleService.ConnectionView::incoming).count();
        for(String tab:List.of("Connections","Incoming requests","Sent requests")){
            long count=switch(tab){
                case "Connections" -> data.connections().size();
                case "Incoming requests" -> incoming;
                default -> data.requests().size()-incoming;
            };
            Button choice=button(tab,tab.equals(circleTab)?"tab-active":null,()->{
                circleTab=tab;
                circlePage(data);
            });
            choice.setGraphic(label(Long.toString(count),"circle-count"));
            choice.setContentDisplay(ContentDisplay.RIGHT);
            choice.setGraphicTextGap(8);
            tabs.getChildren().add(choice);
        }
        VBox panel=card(tabs);
        panel.getStyleClass().add("circle-panel");
        content.getChildren().setAll(heading("My Circle","Manage your connections and requests.",
                buttonWithIcon("plus","Find students","primary",this::findStudents)),panel);
        workspaceScroll.setVvalue(0);
        if(circleTab.equals("Connections")){
            circleDirectory(data,panel);
            return;
        }
        boolean received=circleTab.equals("Incoming requests");
        for(var request:data.requests()){
            if(request.incoming()!=received)continue;
            HBox line=row(avatar(request.otherName(),40),stack(3,label(request.otherName(),"field-label"),
                    label(received?"Wants to join your Circle":"Awaiting response","meta")),space());
            line.getStyleClass().add("circle-entry");
            if(received)line.getChildren().addAll(
                    button("Decline",null,()->act(()->circle.respond(user.id(),request.otherId(),false,List.of()))),
                    button("Accept","primary",()->tagDialog(request.otherId(),true)));
            else line.getChildren().add(button("Cancel request",null,()->act(()->circle.cancelOrRemove(user.id(),request.otherId()))));
            panel.getChildren().add(line);
        }
        if(panel.getChildren().size()==1)
            panel.getChildren().add(label(received?"No incoming requests.":"No pending requests sent.","meta"));
    }

    private void circleDirectory(CircleData data,VBox panel){
        TextField search=text("Search by name or student ID");
        search.setText(circleQuery);
        search.setMinWidth(100);
        HBox.setHgrow(search,Priority.ALWAYS);
        ComboBox<CircleService.Tag> tags=new ComboBox<>();
        var all=new CircleService.Tag(0,"All tags");
        tags.getItems().add(all);
        tags.getItems().addAll(data.tags());
        tags.setConverter(new javafx.util.StringConverter<>(){
            public String toString(CircleService.Tag tag){return tag==null?"":tag.name();}
            public CircleService.Tag fromString(String value){return null;}
        });
        tags.setPrefWidth(175);
        tags.setAccessibleText("Filter by private tag");
        tags.setValue(data.tags().stream().filter(t->Objects.equals(t.id(),circleTag)).findFirst().orElse(all));
        VBox list=stack(0);
        Label count=label("","meta");
        Button reset=button("Reset","text-action",()->{search.clear();tags.setValue(all);});
        panel.getChildren().addAll(row(search,tags,button("Manage tags",null,()->manageTags(data.tags()))),
                row(count,reset,space(),icon("lock",14),label("Only you can see your tags","meta")),list);
        Runnable render=()->{
            circleQuery=search.getText();
            String query=circleQuery.strip().toLowerCase(Locale.ROOT);
            circleTag=tags.getValue().id()==0?null:tags.getValue().id();
            reset.setVisible(!query.isEmpty() || circleTag!=null);
            list.getChildren().clear();
            for(var person:data.connections()){
                var assigned=data.assignments().getOrDefault(person.id(),List.of());
                if(circleTag!=null && assigned.stream().noneMatch(t->t.id()==circleTag))continue;
                if(!person.name().toLowerCase(Locale.ROOT).contains(query)
                        && !person.studentId().toLowerCase(Locale.ROOT).contains(query))continue;
                VBox identity=stack(4,label(person.name(),"circle-name"),label(person.studentId(),"meta"));
                identity.setPrefWidth(185);identity.setMinWidth(100);
                FlowPane badges=new FlowPane(6,5);
                badges.setMinWidth(0);badges.setPrefWrapLength(140);HBox.setHgrow(badges,Priority.ALWAYS);
                for(var tag:assigned)badges.getChildren().add(label(tag.name(),"circle-tag"));
                if(assigned.isEmpty())badges.getChildren().add(label("Untagged","meta"));
                HBox line=row(avatar(person.name(),40),identity,badges,
                        button("Edit tags",null,()->tagDialog(person)),
                        button("Remove","text-action",()->confirm("Remove connection","Remove "+person.name()+" from your Circle?",
                                ()->act(()->circle.cancelOrRemove(user.id(),person.id())))));
                line.setFillHeight(false);
                line.getStyleClass().add("circle-entry");
                list.getChildren().add(line);
            }
            int matches=list.getChildren().size();
            count.setText(matches+" of "+data.connections().size()+" connections");
            if(matches==0)list.getChildren().add(label(data.connections().isEmpty()?
                    "Use Find students to add your first connection.":"No connections match these filters.","meta"));
        };
        search.textProperty().addListener(o->render.run());
        tags.setOnAction(e->render.run());
        render.run();
    }
    private void manageTags(List<CircleService.Tag> tags) {
        VBox editor=card(label("Private tags","heading"),label("Only you can see these tags.","meta"));
        TextField name=text("New tag name");
        HBox.setHgrow(name,Priority.ALWAYS);
        editor.getChildren().add(row(name,button("Create tag","primary",()->{
            String value=name.getText().trim();
            if(!value.isEmpty())act(()->circle.createTag(user.id(),value));
        })));
        for(var tag:tags){
            TextField input=text("Tag name");input.setText(tag.name());
            HBox.setHgrow(input,Priority.ALWAYS);
            Button save=button("Save",null,()->{
                String value=input.getText().trim();
                act(()->circle.renameTag(user.id(),tag.id(),value));
            });
            save.disableProperty().bind(input.textProperty().isEqualTo(tag.name()).or(input.textProperty().isEmpty()));
            editor.getChildren().add(row(input,save,button("Delete","danger",()->confirm("Delete tag","Remove this private tag from your connections?",()->act(()->circle.deleteTag(user.id(),tag.id()))))));
        }
        editor.setMaxWidth(680);
        content.getChildren().setAll(button("← Back to connections",null,()->show(page)),editor);
    }
    private void findStudents() {
        TextInputDialog d=new TextInputDialog();style(d);d.initOwner(stage);d.setTitle("Find students");d.setHeaderText("Search verified students");d.setContentText("Name or student ID:");
        d.showAndWait().ifPresent(query->load(()->circle.findStudents(user.id(),query),students->{
            Dialog<ButtonType> results=new Dialog<>();style(results);results.initOwner(stage);results.setTitle("Find students");results.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
            VBox list=stack(8);if(students.isEmpty())list.getChildren().add(label("No matching students.","meta"));
            for(var p:students)list.getChildren().add(row(avatar(p.name(),44),stack(3,label(p.name(),"field-label"),label(p.studentId(),"meta")),space(),button("Connect","primary",()->{results.close();tagDialog(p.id(),false);})));results.getDialogPane().setContent(list);results.showAndWait();
        }));
    }
    private void tagDialog(CircleService.Student person) { tagDialog(person.id(),null); }
    private void tagDialog(long other,Boolean accept) {
        load(()->new TagData(circle.tags(user.id()),accept==null?circle.connectionTags(user.id()).getOrDefault(other,List.of()).stream().map(CircleService.Tag::id).collect(java.util.stream.Collectors.toSet()):Set.of()),tagData->{
            List<CircleService.Tag> tags=tagData.tags();
            Dialog<ButtonType> d=new Dialog<>();style(d);d.initOwner(stage);d.setTitle("Private tags");ButtonType save=new ButtonType(accept==null?"Save tags":Boolean.TRUE.equals(accept)?"Accept connection":"Send request",ButtonBar.ButtonData.OK_DONE);d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL,save);
            VBox body=stack(8,label("Choose your private tags. Only you can see them.","meta"));Map<CheckBox,Long> choices=new LinkedHashMap<>();
            for(var tag:tags){CheckBox check=new CheckBox(tag.name());check.setSelected(tagData.current().contains(tag.id()));choices.put(check,tag.id());body.getChildren().add(check);} if(!choices.isEmpty() && choices.keySet().stream().noneMatch(CheckBox::isSelected))choices.keySet().iterator().next().setSelected(true);
            d.getDialogPane().setContent(body);Button saveButton=(Button)d.getDialogPane().lookupButton(save);
            saveButton.addEventFilter(javafx.event.ActionEvent.ACTION,e->{List<Long> ids=choices.entrySet().stream().filter(x->x.getKey().isSelected()).map(Map.Entry::getValue).toList();if(ids.isEmpty()){e.consume();error(new IllegalArgumentException("Choose at least one tag."));return;}
                if(accept==null)act(()->circle.setTags(user.id(),other,ids));else if(accept)act(()->circle.respond(user.id(),other,true,ids));else act(()->circle.request(user.id(),other,ids));});
            d.showAndWait();
        });
    }
    private void notificationPage(NoticeData data) {
        content.getChildren().clear();countdowns.clear();updateWindow=null;content.getChildren().add(heading("Notifications","Invitations and activity from your travel network.",button("Mark all read",null,()->act(()->notices.markAllRead(user.id())))));
        boolean any=false;
        for(var invite:data.invitations()) if(invite.status().equals("PENDING")) {
            any=true;Ride ride=data.rides().get(invite.rideId());RideDisplayService.Display display=data.displays().get(invite.rideId());
            VBox panel=card();panel.setPadding(new Insets(20));HBox invitePill=row(icon("calendar",13),label(ride.plannedTrip()?"Trip invitation":"Instant invitation"));invitePill.getStyleClass().addAll("pill","pill-green");HBox top=row(invitePill,space(),label("Awaiting response","pill"));panel.getChildren().add(top);
            panel.getChildren().add(row(portrait(display.hostName(),display.hostPhoto(),36),label(display.hostName()+" invited you","section-title")));panel.getChildren().add(label((ride.title()==null?place(ride.originId())+" → "+place(ride.destinationId()):ride.title())+" · "+dateTime(ride.departure())+" · "+share(ride.estimatedPaisa(),ride.confirmedCount()+1)+" estimated share","meta"));
            Button accept=button("Accept invitation","primary",()->act(()->rides.respondInvitation(invite.id(),user.id(),true)));
            {Label countdown=label("", "pill");countdown.setManaged(false);countdown.setVisible(false);countdown.setUserData(accept);countdowns.put(countdown,invite.expires()!=null && invite.expires().isBefore(ride.departure())?invite.expires():ride.departure());panel.getChildren().add(countdown);}
            panel.getChildren().add(row(accept,button("Decline",null,()->act(()->rides.respondInvitation(invite.id(),user.id(),false))),button("View ride",null,()->detail(ride.id()))));content.getChildren().add(panel);
        }
        for(var notice:data.notices()) if(!notice.kind().equals("RIDE_INVITE") || data.invitations().stream().noneMatch(i->i.status().equals("PENDING")&&Objects.equals(i.rideId(),notice.rideId()))) {
            any=true;HBox line=row(icon(notice.connectionId()!=null?"users":"bell",20),stack(3,label(notice.message(),"field-label"),label(dateTime(notice.created()),"meta")),space());
            if(notice.rideId()!=null)line.getChildren().add(button("View ride",null,()->load(()->{notices.markRead(user.id(),notice.id());return true;},done->detail(notice.rideId()))));
            else if("CONNECTION_REQUEST".equals(notice.kind()))line.getChildren().add(button("Review","primary",()->load(()->{notices.markRead(user.id(),notice.id());return true;},done->{circleTab="Incoming requests";show("My Circle");})));
            VBox item=card(line);
            item.setStyle("-fx-padding: 10 16;");
            if(!notice.read()){
                Label dot=label("New","pill","pill-green");
                Button read=button("Mark read","text-action",()->{});
                long viewer=user.id();
                read.setOnAction(e->load(()->{
                    notices.markRead(viewer,notice.id());
                    return notices.unreadCount(viewer);
                },count->{
                    if(user==null || user.id()!=viewer)return;
                    line.getChildren().removeAll(dot,read);
                    unread.setText(String.valueOf(count));unread.setVisible(count>0);
                }));
                line.getChildren().addAll(dot,read);
            }
            content.getChildren().add(item);
        }
        if(!any)content.getChildren().add(card(label("No notifications yet.","meta")));
    }
    private StackPane portrait(String name,byte[] photo,int size) {
        StackPane frame=avatar(name,size);
        if(photo!=null){
            ImageView view=new ImageView(new Image(new java.io.ByteArrayInputStream(photo),size*2,size*2,true,true));
            view.setFitWidth(size);view.setFitHeight(size);
            view.setClip(new javafx.scene.shape.Circle(size/2.0,size/2.0,size/2.0));
            frame.getChildren().setAll(view);
        }
        return frame;
    }

    private void selectPhoto(){
        FileChooser chooser=new FileChooser();
        chooser.setTitle("Choose profile photo");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JPEG or PNG","*.jpg","*.jpeg","*.png","*.JPG","*.JPEG","*.PNG"));
        File file=chooser.showOpenDialog(stage);
        if(file==null)return;
        int token=pageToken;
        load(()->{
            try(var input=Files.newInputStream(file.toPath())){
                byte[] bytes=input.readNBytes(5*1024*1024+1);
                if(bytes.length>5*1024*1024)throw new IllegalArgumentException("Choose a photo up to 5 MB.");
                String type=file.getName().toLowerCase(Locale.ROOT).endsWith(".png")?"image/png":"image/jpeg";
                return CoverImages.portrait(bytes,type);
            }catch(java.io.IOException ex){throw new IllegalArgumentException("Unable to open this photo. Choose another file.");}
        },photo->{if(token==pageToken)previewPhoto(photo);});
    }

    private void previewPhoto(byte[] photo){
        Dialog<ButtonType> d=new Dialog<>();style(d);d.initOwner(stage);d.setTitle("Profile photo");
        VBox preview=stack(16,portrait(user.name(),photo,172),label("This is how your photo will appear.","meta"));
        preview.setAlignment(Pos.CENTER);d.getDialogPane().setContent(preview);
        ButtonType save=new ButtonType("Save photo",ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL,save);
        d.showAndWait().filter(result->result==save).ifPresent(result->updatePhoto(photo));
    }

    private void updatePhoto(byte[] photo){
        long id=user.id();
        load(()->{auth.savePhoto(id,photo);return auth.getUser(id);},updated->{
            if(user==null || user.id()!=id)return;
            user=updated;
            accountAvatar.getChildren().setAll(portrait(user.name(),photo,36));
            if(page.equals("Profile"))showPortrait();
            toast(photo==null?"Photo removed":"Photo saved");
        });
    }

    private StackPane profileAvatar;
    private Button changePhoto,removePhoto;
    private void showPortrait(){
        profileAvatar.getChildren().setAll(portrait(user.name(),user.photo(),104));
        changePhoto.setText(user.photo()==null?"Add photo":"Change photo");
        removePhoto.setVisible(user.photo()!=null);removePhoto.setManaged(user.photo()!=null);
    }

    private HBox studentBadge(){
        HBox badge=row(Art.icon("check",13,"#75521A"),label("Verified student"));
        badge.setSpacing(5);badge.setMaxWidth(Region.USE_PREF_SIZE);
        badge.getStyleClass().add("student-badge");
        return badge;
    }

    private void profilePage() {
        long id=user.id();String studentId=user.studentId();int token=pageToken;
        load(()->{
            var details=auth.academicDetails(id);
            var prefs=java.util.prefs.Preferences.userNodeForPackage(RideCircleApp.class)
                    .node("profiles/"+UUID.nameUUIDFromBytes((System.getenv("RIDECIRCLE_DB_URL")+"|"+id+"|"+studentId).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            String dept=details.department(),intake=details.intake(),section=details.section();
            if(dept.isBlank())dept=prefs.get("department","");
            if(intake.isBlank())intake=prefs.get("intake",prefs.get("batch",""));
            if(section.isBlank())section=prefs.get("section","");
            if(!dept.equals(details.department()) || !intake.equals(details.intake()) || !section.equals(details.section())){
                auth.updateAcademicDetails(id,dept,intake,section);
                details=new AuthService.AcademicDetails(dept,intake,section);
            }
            prefs.remove("department");prefs.remove("intake");prefs.remove("batch");prefs.remove("section");
            return details;
        },details->{if(user!=null && user.id()==id && token==pageToken)renderProfilePage(details);});
    }

    private void renderProfilePage(AuthService.AcademicDetails details) {
        content.getChildren().clear();
        Button logout=button("Sign out","text-action",()->{user=null;loginPage();});
        content.getChildren().add(row(label("My profile","heading"),space(),logout));

        profileAvatar=new StackPane();profileAvatar.getStyleClass().add("portrait-frame");
        changePhoto=button("Add photo",null,this::selectPhoto);
        removePhoto=button("Remove","text-action",()->confirm("Remove photo","Your initials will appear instead.",()->updatePhoto(null)));
        showPortrait();
        Label displayName=label(user.name(),"profile-name");
        VBox identity=stack(7,studentBadge(),displayName,label(user.studentId(),"profile-email"),label(user.email(),"profile-email"));
        identity.setMinWidth(0);HBox.setHgrow(identity,Priority.ALWAYS);
        VBox actions=stack(6,row(changePhoto,removePhoto),label("JPG or PNG  ·  Up to 5 MB","profile-email"));
        HBox banner=row(profileAvatar,identity,actions);
        banner.setFillHeight(false);banner.setSpacing(22);banner.getStyleClass().add("profile-banner");
        content.getChildren().add(banner);

        TextField name=text("Full name"),contact=text("Phone or contact");
        name.setText(user.name());contact.setText(Objects.toString(user.contact(),""));
        TextField department=text("e.g. Computer Science"),intake=text("e.g. 2026"),section=text("e.g. A");
        department.setText(details.department());intake.setText(details.intake());section.setText(details.section());
        Label privacy=label("Ride hosts can see your contact when you request or join their ride. Other participants see it only when you opt in.","meta");privacy.setWrapText(true);
        Label local=label("Academic details appear in your verified student record.","meta");local.setWrapText(true);
        Button edit=button("Edit profile","text-action",()->{});
        Button save=button("Save changes","primary",()->{});
        Button cancel=button("Cancel",null,this::profilePage);
        VBox personal=card(row(icon("user",21),label("Personal details","section-title"),space(),edit));
        String[] names={"Display name","Contact","Department","Intake","Section"};
        TextField[] fields={name,contact,department,intake,section};
        for(int i=0;i<fields.length;i++){
            Label value=label(fields[i].getText().isBlank()?"—":fields[i].getText(),"field-label");
            value.setWrapText(true);value.setMinWidth(0);
            Label key=label(names[i],"meta");key.setMinWidth(110);
            personal.getChildren().add(row(key,value));
        }
        personal.getChildren().addAll(privacy,local);
        edit.setOnAction(e->{
            personal.getChildren().setAll(row(icon("user",21),label("Edit profile","section-title")),
                    field("Display name",name),field("Contact",contact),privacy,
                    field("Department",department),row(field("Intake",intake),field("Section",section)),local,row(save,cancel));
            name.requestFocus();
        });
        save.setOnAction(e->{
            String value=name.getText().strip(),number=contact.getText().strip();
            String dept=department.getText().strip(),year=intake.getText().strip(),group=section.getText().strip();
            if(value.isEmpty() || value.length()>100 || number.length()>60 || dept.length()>100 || year.length()>30 || group.length()>30){
                toast("Enter a name. Use up to 100 characters for name and department, 60 for contact and 30 for intake and section.");return;
            }
            long id=user.id();
            int token=pageToken;
            personal.setDisable(true);
            work.submit(()->{
                try{
                    auth.updateProfile(id,value,number);
                    auth.updateAcademicDetails(id,dept,year,group);
                    var updated=auth.getUser(id);
                    Platform.runLater(()->{
                        if(user==null || user.id()!=id)return;
                        user=updated;userName.setText(user.name());
                        accountAvatar.getChildren().setAll(portrait(user.name(),user.photo(),36));
                        if(token==pageToken)profilePage();
                        toast("Profile saved");
                    });
                }catch(Exception failure){
                    Platform.runLater(()->{personal.setDisable(false);error(failure);});
                }
            });
        });
        PasswordField old=new PasswordField(),fresh=new PasswordField();
        fresh.setPromptText("At least 8 characters");
        Button change=button("Update password",null,()->{
            String current=old.getText(),next=fresh.getText();long id=user.id();
            load(()->{auth.changePassword(id,current,next);return true;},ok->{
                old.clear();fresh.clear();toast("Password changed");
            });
        });
        VBox security=card(row(icon("lock",21),label("Security","section-title")),
                field("Current password",old),field("New password",fresh),change);
        HBox columns=row(personal,security);columns.setAlignment(Pos.TOP_LEFT);columns.setSpacing(18);
        for(VBox box:List.of(personal,security)){
            box.setMaxHeight(Region.USE_PREF_SIZE);box.getStyleClass().add("profile-section");box.setPrefWidth(400);box.setMinWidth(0);
            HBox.setHgrow(box,Priority.ALWAYS);
        }
        content.getChildren().add(columns);
    }
}
