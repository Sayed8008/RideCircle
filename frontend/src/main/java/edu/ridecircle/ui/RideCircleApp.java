package edu.ridecircle.ui;

import edu.ridecircle.model.*;
import edu.ridecircle.service.*;
import javafx.animation.*;
import javafx.application.*;
import javafx.geometry.*;
import javafx.scene.*;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.*;

/** Native RideCircle application. Services own business rules; this class owns only presentation. */
public final class RideCircleApp extends Application {
    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
    private final AuthService auth = new AuthService();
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
    private AuthService.User user;
    private List<Places.Place> locations = List.of();
    private String page = "Home", circleTab = "Connections", journeyTab = "Upcoming";
    private boolean circleOnly, availableOnly;
    private LocalTime afterTime;
    private Long fromId, toId, tagId;
    private String transport;
    private LocalDate searchDate;
    private int pageToken;
    private Timeline poll;
    private final AtomicBoolean polling=new AtomicBoolean();
    private long lastNoticeId;
    private final Map<Label,Instant> countdowns=new HashMap<>();
    

    @Override public void start(Stage primary) {
        stage=primary;
        stage.setTitle("RideCircle · Campus travel");
        stage.setMinWidth(980); stage.setMinHeight(690);
        loginPage(false);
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

    private void act(Runnable job) { load(() -> { job.run(); return true; }, ignored -> show(page)); }
    private void style(Dialog<?> dialog) { dialog.getDialogPane().getStylesheets().add(Objects.requireNonNull(getClass().getResource("/ui/ridecircle.css")).toExternalForm()); }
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
        Scene scene=new Scene(root,1440,1000);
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
        scroll.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, e -> {
            if(e.isControlDown()) { changeZoom(e.getDeltaY()>0?.1:-.1);e.consume();return; }
            Node node=scroll.getContent();if(node==null)return;
            double overflow=node.getBoundsInLocal().getHeight()-scroll.getViewportBounds().getHeight();
            if(overflow>0 && e.getDeltaY()!=0){scroll.setVvalue(Math.max(0,Math.min(1,scroll.getVvalue()-e.getDeltaY()*1.6/overflow)));e.consume();}
        });
    }

    private void loginPage(boolean register) {
        if(poll!=null) poll.stop();countdowns.clear();
        VBox form=stack(14);
        form.setMaxWidth(410); form.getStyleClass().add("card"); form.setPadding(new Insets(28));
        Label title=label(register?"Join RideCircle":"Welcome back","heading");
        form.getChildren().addAll(brandImage("brand-logo.png",235),title,label(register?"Activate your verified campus account.":"Sign in to your campus travel network.","sub"));
        TextField id=text(register?"Student ID":"Student ID or email"); form.getChildren().add(field(register?"Student ID":"Student ID or email",id));
        TextField email=text("Email address"), code=text("Single-use activation code");
        if(register) form.getChildren().addAll(field("Roster email",email),field("Activation code",code));
        PasswordField password=new PasswordField(); password.setPromptText("Password"); form.getChildren().add(field("Password",password));
        Label loginError=label("","form-error");
        loginError.setWrapText(true);loginError.setMaxWidth(330);loginError.setVisible(false);loginError.setManaged(false);
        Button submit=button(register?"Create account":"Sign in","primary",()->{});
        Button switchMode=button(register?"Already registered? Sign in":"Have an activation code? Register",null,()->loginPage(!register));
        submit.setDefaultButton(true);
        submit.setOnAction(event -> {
            String identity=id.getText().trim(),address=email.getText().trim(),activation=code.getText().trim(),secret=password.getText();
            if(identity.isBlank() || secret.isBlank()) {
                loginError.setText("Enter your student ID or email and password.");loginError.setVisible(true);loginError.setManaged(true);return;
            }
            loginError.setVisible(false);loginError.setManaged(false);
            submit.setDisable(true);switchMode.setDisable(true);submit.setText("Please wait…");
            work.submit(() -> {
                try {
                    AuthService.User account=register?auth.register(identity,address,activation,secret):auth.login(identity,secret);
                    Platform.runLater(() -> signedIn(account));
                } catch(Exception failure) {
                    Platform.runLater(() -> {
                        loginError.setText(errorMessage(failure));loginError.setVisible(true);loginError.setManaged(true);
                        submit.setDisable(false);switchMode.setDisable(false);submit.setText(register?"Create account":"Sign in");
                    });
                }
            });
        });
        submit.setMaxWidth(Double.MAX_VALUE);form.getChildren().addAll(loginError,submit,switchMode);
        VBox welcome=stack(16,label("YOUR CAMPUS TRAVEL NETWORK","eyebrow"),label("Good journeys\nstart together.","login-hero-title"),label("Find familiar faces, share a ride and make every journey more affordable.","login-hero-copy"));
        welcome.getStyleClass().add("login-hero");welcome.setPrefWidth(480);welcome.setAlignment(Pos.CENTER_LEFT);
        ImageView art=new ImageView(new Image(new File("reference/assets/home-hero.png").toURI().toString()));art.setFitWidth(320);art.setPreserveRatio(true);welcome.getChildren().add(art);
        HBox panel=row(welcome,form);panel.setAlignment(Pos.CENTER);panel.setSpacing(0);panel.setMaxWidth(920);form.setMinWidth(360);form.setPadding(new Insets(38));
        StackPane root=new StackPane(panel);root.getStyleClass().add("workspace");setScene(root);
        welcome.visibleProperty().bind(stage.widthProperty().greaterThan(1000));welcome.managedProperty().bind(welcome.visibleProperty());
    }
    private void signedIn(AuthService.User u) {
        user=u;
        load(()->notices.inbox(u.id(),0),list->{lastNoticeId=list.isEmpty()?0:list.get(0).id();});
        load(places::all, list -> { locations=list; buildShell(); show("Home"); startPolling(); });
    }
    private void buildShell() {
        shell=new BorderPane();
        VBox side=new VBox(5); side.getStyleClass().add("sidebar"); side.setPrefWidth(218);
        HBox brand=row(brandImage("brand-icon.png",38),stack(0,label("RideCircle","brand-title"),label("CAMPUS TRAVEL","brand-sub")));
        brand.setPadding(new Insets(0,8,34,8)); side.getChildren().addAll(brand,label("W O R K S P A C E","nav-label"));
        for(String name:List.of("Home","Instant","Trips","My Circle","My Journeys")) {
            String symbol=switch(name) { case "Home"->"home"; case "Instant"->"zap"; case "Trips"->"calendar"; case "My Circle"->"users"; default->"ticket"; };
            Button nav=button(name,null,()->show(name)); nav.setGraphic(icon(symbol,20)); nav.getStyleClass().add("nav"); nav.setMaxWidth(Double.MAX_VALUE); nav.setUserData(name); side.getChildren().add(nav);
        }
        Region spacer=new Region(); VBox.setVgrow(spacer,Priority.ALWAYS); side.getChildren().add(spacer);
        Button profile=button("Profile",null,()->show("Profile")); profile.setGraphic(icon("user",20)); profile.getStyleClass().add("nav"); profile.setMaxWidth(Double.MAX_VALUE); profile.setUserData("Profile"); side.getChildren().add(profile);
        shell.setLeft(side);
        crumb=label("Home","field-label"); userName=label(user.name()); unread=label("", "pill"); unread.setVisible(false);
        Button bell=button("",null,()->show("Notifications")); bell.setGraphic(icon("bell",20));bell.getStyleClass().add("icon-button");
        zoomLabel=label("100%","meta");Button smaller=button("−","text-action",()->changeZoom(-.1));Button bigger=button("+","text-action",()->changeZoom(.1));
        HBox top=row(label("Workspace   /","meta"),crumb,space(),smaller,zoomLabel,bigger,bell,unread,avatar(user.name(),36),stack(1,userName,label("Verified student","meta"))); top.getStyleClass().add("topbar");
        VBox main=new VBox(top); VBox.setVgrow(main,Priority.ALWAYS); shell.setCenter(main);
        ScrollPane scroll=new ScrollPane(); scroll.setFitToWidth(true); scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER); scroll.setStyle("-fx-background-color:transparent;-fx-background:transparent;");
        workspaceScroll=scroll;smoothScroll(scroll);content=new VBox(20); content.getStyleClass().add("workspace"); scroll.setContent(content); VBox.setVgrow(scroll,Priority.ALWAYS); main.getChildren().add(scroll);
        setScene(shell);
    }
    private void show(String target) {
        if(user==null) return;
        if(!target.equals(page) && (target.equals("Instant") || target.equals("Trips"))) {afterTime=null;searchDate=null;fromId=toId=tagId=null;transport=null;circleOnly=false;availableOnly=false;}
        countdowns.clear();page=target;if(workspaceScroll!=null)workspaceScroll.setVvalue(0);content.setPadding(new Insets(30,32,48,32)); pageToken++; int token=pageToken;
        long noticeUser=user.id();
        load(()->notices.unreadCount(noticeUser),count->{
            if(user!=null && user.id()==noticeUser){unread.setText(String.valueOf(count));unread.setVisible(count>0);}
        });
        crumb.setText(target);
        userName.setText(user.name());
        if(shell.getLeft() instanceof VBox side) for(Node n:side.getChildren()) if(n instanceof Button b) { b.getStyleClass().remove("nav-active"); if(target.equals(b.getUserData())) b.getStyleClass().add("nav-active"); }
        content.getChildren().setAll(label("Loading…","meta"));
        switch(target) {
            case "Home" -> load(this::homeData, d -> { if(token==pageToken) home(d); });
            case "Instant", "Trips" -> discover(target.equals("Instant"),token);
            case "My Circle" -> load(() -> new CircleData(circle.connections(user.id(),tagId),circle.connectionRequests(user.id()),circle.tags(user.id()),circle.connectionTags(user.id())),d->{if(token==pageToken) circlePage(d);});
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
        poll=new Timeline(new KeyFrame(Duration.seconds(1),e->{
            countdowns.forEach((label,expiry)->{
                long remaining=Math.max(0,(java.time.Duration.between(Instant.now(),expiry).toMillis()+999)/1000);
                boolean warning=remaining<=600;
                label.setVisible(warning); label.setManaged(label.getStyleClass().contains("instant-countdown") || warning);
                label.setText(remaining==0?"00:00 — Departure time reached":String.format("%02d:%02d left",remaining/60,remaining%60));
                label.getStyleClass().removeAll("countdown-warning","countdown-urgent");
                label.getStyleClass().add(remaining<=60?"countdown-urgent":"countdown-warning");
                if(remaining==0 && label.getUserData() instanceof Button action)action.setDisable(true);
            });
        }));poll.setCycleCount(Animation.INDEFINITE);poll.play();
    }
    private VBox heading(String title,String subtitle,Node action) {
        HBox line=row(stack(5,label("YOUR CAMPUS TRAVEL NETWORK","eyebrow"),label(title,"heading"),label(subtitle,"sub")),space());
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
        load(() -> searchData(filter), d->{ if(token==pageToken) discoveryPage(instant,d); });
    }
    private record SearchData(List<Ride> rides,List<CircleService.Tag> tags,List<CircleService.Student> friends,Map<Long,RideDisplayService.Display> displays) {}
    private SearchData searchData(RideService.SearchFilter filter) { List<Ride> found=rides.search(user.id(),filter); return new SearchData(found,circle.tags(user.id()),circle.connections(user.id(),null),displayService.forRides(found,user.id())); }
    private void instantPage(SearchData initial) {
        VBox root=stack(14), results=stack(12);
        root.getStyleClass().add("instant-page");
        content.getChildren().setAll(root);
        root.getChildren().add(row(label("Instant","heading"),label("Today · "+today().format(DateTimeFormatter.ofPattern("d MMM")),"meta"),space(),buttonWithIcon("plus","Host ride","primary",()->publishDialog(false))));
        ComboBox<Places.Place> from=placeChoice("Any origin",fromId),to=placeChoice("Any destination",toId);
        ComboBox<String> vehicle=new ComboBox<>();
        vehicle.getItems().addAll("Any transport","CNG","CAR","MICROBUS");
        vehicle.setValue(transport==null?"Any transport":transport);
        ComboBox<CircleService.Tag> tags=new ComboBox<>();
        tags.getItems().add(new CircleService.Tag(0,"All tags"));tags.getItems().addAll(initial.tags());
        tags.setValue(tags.getItems().stream().filter(t->Objects.equals(t.id(),tagId)).findFirst().orElse(tags.getItems().get(0)));
        ToggleButton circleToggle=new ToggleButton("My Circle");circleToggle.setSelected(circleOnly);
        TextField after=text("HH:mm");after.setPrefColumnCount(5);after.setText(afterTime==null?"":afterTime.toString());
        CheckBox available=new CheckBox("Open places only");available.setSelected(availableOnly);
        Label count=label("","section-title"),message=label("","instant-error");
        message.setWrapText(true);
        final int[] revision={0};final boolean[] resetting={false};
        Runnable refresh=()->{
            if(resetting[0])return;
            try { afterTime=after.getText().isBlank()?null:LocalTime.parse(after.getText().trim()); }
            catch(java.time.format.DateTimeParseException ex){message.setText("Use HH:mm, for example 16:30.");return;}
            message.setText("");
            fromId=from.getValue()==null?null:from.getValue().id();toId=to.getValue()==null?null:to.getValue().id();
            transport="Any transport".equals(vehicle.getValue())?null:vehicle.getValue();
            circleOnly=circleToggle.isSelected();tagId=circleOnly && tags.getValue().id()!=0?tags.getValue().id():null;
            tags.setDisable(!circleOnly);availableOnly=available.isSelected();
            int request=++revision[0], token=pageToken;long viewer=user.id();
            RideService.SearchFilter filter=new RideService.SearchFilter(true,null,afterTime,fromId,toId,transport,availableOnly,circleOnly,tagId);
            count.setText("Updating rides…");
            work.submit(()->{
                try {
                    List<Ride> found=rides.search(viewer,filter);
                    SearchData data=new SearchData(found,initial.tags(),initial.friends(),displayService.forRides(found,viewer));
                    Platform.runLater(()->{if(token==pageToken && request==revision[0])renderDiscoveryResults(results,count,data);});
                } catch(Exception ex) {
                    ex.printStackTrace(System.err);
                    Platform.runLater(()->{if(token==pageToken && request==revision[0]){count.setText("Could not update rides");message.setText(errorMessage(ex));}});
                }
            });
        };
        from.setOnAction(e->refresh.run());to.setOnAction(e->refresh.run());vehicle.setOnAction(e->refresh.run());
        circleToggle.setOnAction(e->refresh.run());tags.setOnAction(e->refresh.run());available.setOnAction(e->refresh.run());
        after.setOnAction(e->refresh.run());
        after.focusedProperty().addListener((o,old,focused)->{if(!focused)refresh.run();});
        tags.setDisable(!circleOnly);
        Button reset=button("Reset filters","text-action",()->{
            resetting[0]=true;
            from.setValue(null);to.setValue(null);vehicle.setValue("Any transport");tags.setValue(tags.getItems().get(0));
            circleToggle.setSelected(false);available.setSelected(false);after.clear();
            resetting[0]=false;refresh.run();
        });
        HBox routeFilters=row(field("From",from),field("To",to),field("Vehicle",vehicle));
        for(Node n:routeFilters.getChildren()){HBox.setHgrow(n,Priority.ALWAYS);((Region)n).setMaxWidth(Double.MAX_VALUE);}
        FlowPane options=new FlowPane(10,8,circleToggle,tags,field("Depart after",after),available,reset);
        options.setAlignment(Pos.CENTER_LEFT);
        VBox filters=card(routeFilters,options);filters.getStyleClass().add("instant-filters");
        root.getChildren().addAll(filters,row(count,space()),message,results);
        message.managedProperty().bind(message.textProperty().isNotEmpty());
        renderDiscoveryResults(results,count,initial);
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
        if(instant){instantPage(data);return;}
        content.getChildren().clear();
        displays=data.displays();
        content.getChildren().add(heading(instant?"Instant":"Trips",instant?"Find people going your way today.":"Plan shared journeys from tomorrow through the next 30 days.",buttonWithIcon("plus",instant?"Host ride":"Host trip","primary",()->publishDialog(!instant))));
        VBox results=stack(12);
        Label resultCount=label("", "section-title");
        final int[] revision={0};
        Runnable refresh=()->{
            int request=++revision[0], token=pageToken;
            RideService.SearchFilter filter=new RideService.SearchFilter(instant,instant?null:searchDate,afterTime,fromId,toId,transport,availableOnly,circleOnly,tagId);
            load(()->searchData(filter), fresh->{
                if(token!=pageToken || request!=revision[0])return;
                renderDiscoveryResults(results,resultCount,fresh);
            });
        };
        VBox filters=card(); filters.setPadding(new Insets(14));
        ComboBox<Places.Place> from=placeChoice("Any origin",fromId),to=placeChoice("Any destination",toId);
        ComboBox<String> vehicle=new ComboBox<>(); vehicle.getItems().addAll("Any transport","CNG","Car","Microbus"); vehicle.setValue(transport==null?"Any transport":transport); vehicle.setMaxWidth(Double.MAX_VALUE);
        DatePicker date=new DatePicker(searchDate);date.setPromptText("Any date");
        TextField todayField=text("");todayField.setText("Today · "+today().format(DateTimeFormatter.ofPattern("d MMM")));todayField.setEditable(false);
        HBox fields=row(field("From",from),field("To",to),field("Departure",instant?todayField:date),field("Transport",vehicle));
        for(Node n:fields.getChildren()) HBox.setHgrow(n,Priority.ALWAYS);
        Runnable change=()->{fromId=from.getValue()==null?null:from.getValue().id();toId=to.getValue()==null?null:to.getValue().id();transport="Any transport".equals(vehicle.getValue())?null:vehicle.getValue().toUpperCase();searchDate=instant?null:date.getValue();refresh.run();};
        from.setOnAction(e->change.run()); to.setOnAction(e->change.run()); vehicle.setOnAction(e->change.run()); if(!instant)date.setOnAction(e->change.run());
        StackPane circleIcon=new StackPane(icon("users",23));circleIcon.getStyleClass().add("circle-icon");circleIcon.setMinSize(41,41);circleIcon.setMaxSize(41,41);HBox circleLine=row(circleIcon,stack(1,label("My Circle","circle-title"),label("Only show journeys hosted by your connections.","meta")),space()); circleLine.getStyleClass().add("circle-filter");
        ComboBox<CircleService.Tag> tags=new ComboBox<>(); tags.getItems().add(new CircleService.Tag(0,"All tags")); tags.getItems().addAll(data.tags()); tags.setValue(data.tags().stream().filter(t->Objects.equals(t.id(),tagId)).findFirst().orElse(tags.getItems().get(0)));
        tags.setVisible(circleOnly);tags.setManaged(circleOnly);tags.setOnAction(e->{tagId=tags.getValue().id()==0?null:tags.getValue().id(); circleOnly=tagId!=null || circleOnly; refresh.run();});
        ToggleButton toggle=new ToggleButton();toggle.getStyleClass().add("circle-switch");Region knob=new Region();knob.setMinSize(18,18);knob.setMaxSize(18,18);knob.getStyleClass().add("switch-knob");toggle.setGraphic(knob); toggle.setSelected(circleOnly); toggle.setOnAction(e->{circleOnly=toggle.isSelected(); if(!circleOnly) tagId=null;tags.setVisible(circleOnly);tags.setManaged(circleOnly);refresh.run();});
        circleLine.getChildren().addAll(tags,toggle); filters.getChildren().addAll(fields,circleLine); content.getChildren().add(filters);
        HBox section=row(resultCount,space(),button("More filters","text-action",this::extraFilters),button("Clear filters","text-action",()->{fromId=toId=tagId=null;transport=null;searchDate=null;afterTime=null;availableOnly=false;circleOnly=false;show(page);})); content.getChildren().add(section);
        content.getChildren().add(results);
        renderDiscoveryResults(results,resultCount,data);
    }
    private void renderDiscoveryResults(VBox results,Label count,SearchData data) {
        countdowns.clear();
        displays=data.displays();
        count.setText(data.rides().size()+" available rides");
        TilePane grid=rideGrid();
        Set<Long> connected=new HashSet<>();
        for(var friend:data.friends())connected.add(friend.id());
        for(Ride ride:data.rides())grid.getChildren().add(rideCard(ride,connected.contains(ride.hostId())));
        results.getChildren().setAll(data.rides().isEmpty()?card(label("No rides match these filters.","meta")):grid);
    }
    private TilePane rideGrid() {
        TilePane grid = new TilePane();
        grid.setHgap(15);
        grid.setVgap(15);
        grid.setTileAlignment(Pos.TOP_LEFT);
        grid.setPrefColumns(2);
        grid.prefTileWidthProperty().bind(javafx.beans.binding.Bindings.when(content.widthProperty().lessThan(800))
                .then(content.widthProperty().subtract(64))
                .otherwise(content.widthProperty().subtract(79).divide(2)));
        grid.setMaxWidth(Double.MAX_VALUE);
        return grid;
    }
    private void extraFilters() {
        Dialog<ButtonType> dialog=new Dialog<>();style(dialog);dialog.initOwner(stage);dialog.setTitle("More filters");ButtonType apply=new ButtonType("Apply",ButtonBar.ButtonData.OK_DONE);dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL,apply);
        TextField after=text("HH:mm");if(afterTime!=null)after.setText(afterTime.toString());CheckBox available=new CheckBox("Only rides with open places");available.setSelected(availableOnly);
        dialog.getDialogPane().setContent(stack(12,field("Depart after",after),available));
        Button save=(Button)dialog.getDialogPane().lookupButton(apply);save.addEventFilter(javafx.event.ActionEvent.ACTION,e->{try{if(!page.equals("Instant") && searchDate==null && !after.getText().isBlank())throw new IllegalArgumentException("Choose a departure date before setting a time.");afterTime=after.getText().isBlank()?null:LocalTime.parse(after.getText().trim());availableOnly=available.isSelected();show(page);}catch(Exception x){e.consume();error(new IllegalArgumentException("Use HH:mm for departure time."));}});dialog.showAndWait();
    }
    private void cropCover(ImageView view,double ratio) {
        Image image=view.getImage();double width=image.getWidth(),height=image.getHeight();
        if(width<=0 || height<=0)return;
        double cropHeight=Math.min(height,width/ratio),cropWidth=Math.min(width,height*ratio);
        view.setViewport(new javafx.geometry.Rectangle2D((width-cropWidth)/2,(height-cropHeight)/2,cropWidth,cropHeight));
    }
    private void decorateCover(StackPane cover) {
        Pane rings=new Pane();rings.setMouseTransparent(true);rings.prefWidthProperty().bind(cover.widthProperty());rings.prefHeightProperty().bind(cover.heightProperty());
        javafx.scene.shape.Circle right=new javafx.scene.shape.Circle(200);right.centerXProperty().bind(rings.widthProperty().subtract(50));right.setCenterY(-25);right.setFill(Color.TRANSPARENT);right.setStroke(Color.web("#d4f1e655"));right.setStrokeWidth(1);
        javafx.scene.shape.Circle left=new javafx.scene.shape.Circle(170);left.setCenterX(5);left.centerYProperty().bind(rings.heightProperty().add(90));left.setFill(Color.TRANSPARENT);left.setStroke(Color.web("#d4f1e655"));left.setStrokeWidth(1);
        rings.getChildren().addAll(right,left);cover.getChildren().add(0,rings);
        javafx.scene.shape.Rectangle clip=new javafx.scene.shape.Rectangle();clip.widthProperty().bind(cover.widthProperty());clip.heightProperty().bind(cover.heightProperty());clip.setArcWidth(24);clip.setArcHeight(24);cover.setClip(clip);
    }
    private VBox rideCard(Ride r,boolean known) { return rideCard(r,known,false); }
    private VBox rideCard(Ride r,boolean known,boolean journey) {
        boolean instantDiscovery=page.equals("Instant") && !journey;
        boolean trip=r.plannedTrip() && !r.departure().atZone(DHAKA).toLocalDate().equals(today());
        VBox card=card(); card.setFillWidth(true); card.setMinWidth(0); card.setMaxWidth(Double.MAX_VALUE); GridPane.setHgrow(card,Priority.ALWAYS);
        if(instantDiscovery){card.getStyleClass().add("instant-card");card.setSpacing(8);card.setMaxHeight(Region.USE_PREF_SIZE);}
        if(trip) {
            byte[] cover=displays.containsKey(r.id())?displays.get(r.id()).cover():null;
            if(cover!=null) { StackPane imageBox=new StackPane();imageBox.setMinWidth(0);imageBox.prefHeightProperty().bind(card.widthProperty().subtract(30).divide(2.5));ImageView img=new ImageView(new Image(new java.io.ByteArrayInputStream(cover)));img.setPreserveRatio(false);cropCover(img,3.5);img.fitWidthProperty().bind(imageBox.widthProperty());img.fitHeightProperty().bind(imageBox.heightProperty());imageBox.getChildren().add(img);javafx.scene.shape.Rectangle clip=new javafx.scene.shape.Rectangle();clip.widthProperty().bind(imageBox.widthProperty());clip.heightProperty().bind(imageBox.heightProperty());clip.setArcWidth(24);clip.setArcHeight(24);imageBox.setClip(clip);card.getChildren().add(imageBox); }
            else { Label coverEyebrow=label("RIDECIRCLE · "+(r.returnDeparture()!=null?"ROUND TRIP":"SHARED JOURNEY"),"meta");coverEyebrow.setStyle("-fx-text-fill:#d3eee6;");Label coverTitle=label(r.title()==null?place(r.originId())+" → "+place(r.destinationId()):r.title(),"heading");coverTitle.setStyle("-fx-text-fill:white;");VBox coverCopy=stack(5,coverEyebrow,coverTitle);coverCopy.setAlignment(Pos.CENTER);coverCopy.setMaxSize(Region.USE_PREF_SIZE,Region.USE_PREF_SIZE);coverTitle.setStyle("-fx-text-fill:white;-fx-font-size:25px;-fx-font-weight:bold;");StackPane coverBox=new StackPane(coverCopy); coverBox.setMinWidth(0); coverBox.prefHeightProperty().bind(card.widthProperty().subtract(30).divide(2.5));coverBox.setStyle("-fx-background-color:linear-gradient(to bottom right,#143d40,#246a66,#5c9890);-fx-background-radius:12;"); decorateCover(coverBox);card.getChildren().add(coverBox); }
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
        HBox kicker=instantDiscovery?row(kind,space()):row(kind,space(),departureCountdown);
        if(known) kicker.getChildren().add(label("♧ In your Circle","pill","pill-green"));
        else if(!instantDiscovery && r.hostId()==user.id()) kicker.getChildren().add(label("Hosted by you","pill"));
        card.getChildren().add(kicker);
        if(trip && r.title()!=null && !r.title().isBlank()) card.getChildren().add(label(r.title(),"section-title"));
        HBox vehicleBadge=row(Art.icon("car",15,"-rc-muted"),label(transportName(r.transport())));vehicleBadge.getStyleClass().addAll("vehicle",r.transport().equals("CNG")?"vehicle-cng":r.transport().equals("CAR")?"vehicle-car":"vehicle-microbus");
        HBox route=row(icon("pin",17),label(place(r.originId())+(r.returnDeparture()!=null?"  ⇄  ":"  →  ")+place(r.destinationId()),"route"),space(),vehicleBadge); route.getStyleClass().add("route-strip"); card.getChildren().add(route);
        card.getChildren().add(row(icon("clock",15),label((trip?"Outbound · ":"")+(r.departure().atZone(DHAKA).toLocalDate().equals(today())?dayTime(r.departure()):dateTime(r.departure())),"meta")));
        if(r.returnDeparture()!=null) card.getChildren().add(row(icon("calendar",15),label("Return · "+dateTime(r.returnDeparture()),"meta")));
        String hostName=hostName(r); card.getChildren().add(row(avatar(hostName,34),label(hostName,"field-label")));
        Pane seats;
        if(r.capacity()<=8) { HBox bar=new HBox(8);bar.setAlignment(Pos.CENTER);seats=bar; }
        else { FlowPane bar=new FlowPane(8,8);bar.setAlignment(Pos.CENTER);seats=bar; }
        seats.setPadding(new Insets(9,0,7,0));
        for(int i=0;i<r.capacity();i++) { String type=i==0?"Host":i<r.confirmedCount()?"Joined":"Open"; VBox seat=seat(type); if(seats instanceof HBox) { seat.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(seat,Priority.ALWAYS); } else seat.setPrefWidth(52); seats.getChildren().add(seat); }
        card.getChildren().add(seats);
        if(instantDiscovery)card.getChildren().add(departureCountdown);
        boolean member=isMember(r); int count=instantDiscovery?Math.min(r.capacity(),r.confirmedCount()+(member?0:1)):r.confirmedCount()+(member?0:1);
        int saved=Fares.savingsPercent(count);
        VBox fare=stack(8); fare.getStyleClass().add("fare");
        HBox fareTop=row(coinTile(),stack(0,label(member?"Your current share":"Your share if accepted","meta"),row(label(share(r.estimatedPaisa(),count),"money"),label("/person","meta"))),space(),label(saved+"% ↓","savings"));
        if(r.hostId()==user.id())fareTop.getChildren().add(button("Manage",null,()->detail(r.id())));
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
    private void publishDialog(boolean trip) { load(()->circle.connections(user.id(),null),friends->publishForm(trip,friends)); }
    private void publishForm(boolean trip,List<CircleService.Student> friends) {
        Dialog<ButtonType> d=new Dialog<>(); style(d);d.initOwner(stage); d.setTitle(trip?"Plan a trip":"Host an Instant ride"); d.getDialogPane().getStyleClass().add("publish-dialog");
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL,new ButtonType("Publish ride",ButtonBar.ButtonData.OK_DONE));
        ComboBox<Places.Place> from=placeChoice("Origin",null),to=placeChoice("Destination",null);
        TextField title=text("Optional trip title"), meet=text("e.g. Main gate"), returnMeet=text("Return meeting point"), cost=text("Estimated total BDT");
        TextArea notes=new TextArea(); notes.setPromptText("Anything riders should know?"); notes.setPrefRowCount(2);
        DatePicker date=new DatePicker(trip?today().plusDays(1):today()); date.setDisable(!trip);
        TextField time=text("HH:mm"),duration=text("Minutes");LocalTime defaultTime=trip?LocalTime.of(9,0):LocalTime.now(DHAKA).plusMinutes(30);if(!trip && defaultTime.isBefore(LocalTime.now(DHAKA)))defaultTime=LocalTime.of(23,59);time.setText(defaultTime.format(DateTimeFormatter.ofPattern("HH:mm")));duration.setText("45");
        ComboBox<String> vehicle=new ComboBox<>();vehicle.getItems().addAll("CNG","CAR","MICROBUS");vehicle.setValue("CNG");
        Spinner<Integer> capacity=new Spinner<>(2,12,3);capacity.setEditable(true);
        CheckBox arranged=new CheckBox("Transport arranged");
        CheckBox round=new CheckBox("Round trip"); DatePicker retDate=new DatePicker(trip?today().plusDays(2):today());TextField retTime=text("HH:mm"),retDuration=text("Minutes");retTime.setText("18:00");retDuration.setText("45");
        VBox form=stack(18); form.setPadding(new Insets(16));
        Label introduction=label(trip?"Plan the route, share the fare, invite your Circle.":"A shared ride for today. Add your route and departure below.","sub");
        introduction.setWrapText(true);
        form.getChildren().add(stack(5,label(trip?"Plan a trip":"Host an Instant ride","heading"),introduction));
        List<CheckBox> inviteBoxes=new ArrayList<>();
        final byte[][] coverBytes={null}; final String[] coverMime={null};
        if(trip) form.getChildren().add(field("Title",title));
        form.getChildren().addAll(label("Route & departure","section-title"),row(field("From",from),field("To",to)),row(field("Departure",date),field("Time",time),field("Duration",duration)),field("Meeting point",meet),label("Transport & shared fare","section-title"),row(field("Transport",vehicle),field("Seats including you",capacity)),field("Total estimated fare (BDT)",cost),label("Enter the full transport cost. RideCircle splits it among confirmed participants.","meta"),arranged,field("Notes · optional",notes));
        VBox returnFields=stack(10,row(field("Return date",retDate),field("Return time",retTime)),row(field("Return duration",retDuration),field("Return meeting point",returnMeet)));
        if(trip) { form.getChildren().add(round); round.setOnAction(e->{if(round.isSelected())form.getChildren().add(returnFields);else form.getChildren().remove(returnFields);});
            StackPane preview=new StackPane();preview.setPrefHeight(140);preview.setStyle("-fx-background-color:linear-gradient(to bottom right,#143d40,#246a66,#5c9890);-fx-background-radius:12;");Label previewText=label("Trip cover preview","section-title");previewText.setStyle("-fx-text-fill:white;");preview.getChildren().add(previewText);decorateCover(preview);
            Button choose=button("Choose cover image",null,()->{ FileChooser chooser=new FileChooser();chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JPEG or PNG","*.jpg","*.jpeg","*.png"));File file=chooser.showOpenDialog(stage);if(file!=null)try { coverBytes[0]=Files.readAllBytes(file.toPath());coverMime[0]=file.getName().toLowerCase().endsWith(".png")?"image/png":"image/jpeg";ImageView image=new ImageView(new Image(file.toURI().toString()));image.fitWidthProperty().bind(preview.widthProperty());image.fitHeightProperty().bind(preview.heightProperty());image.setPreserveRatio(false);preview.getChildren().setAll(image); }catch(Exception ex){error(ex);} });
            Button remove=button("Remove cover",null,()->{coverBytes[0]=null;coverMime[0]=null;preview.getChildren().setAll(previewText);});
            form.getChildren().addAll(field("Cover image",preview),row(choose,remove));
        }
        if(!friends.isEmpty()) { form.getChildren().add(label("Invite from My Circle","section-title")); for(var friend:friends){CheckBox check=new CheckBox(friend.name());check.setUserData(friend.id());inviteBoxes.add(check);form.getChildren().add(check);} }
        ScrollPane scroll=new ScrollPane(form); scroll.setFitToWidth(true);smoothScroll(scroll); scroll.setPrefViewportHeight(Math.min(570,stage.getHeight()-230));scroll.setPrefViewportWidth(650);
        Label validation=label("","form-error");validation.setWrapText(true);validation.setMaxWidth(640);validation.setVisible(false);validation.setManaged(false);
        d.getDialogPane().setContent(stack(8,scroll,validation));
        Button publish=(Button)d.getDialogPane().lookupButton(d.getDialogPane().getButtonTypes().get(1));
        publish.getStyleClass().add("primary");
        publish.addEventFilter(javafx.event.ActionEvent.ACTION,e->{
            e.consume();
            validation.setVisible(false);validation.setManaged(false);
            try {
                capacity.commitValue();
                if(date.getValue()==null || (trip && round.isSelected() && retDate.getValue()==null)) throw new IllegalArgumentException("Choose a departure date.");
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
                if(returnDeparture!=null && !returnDeparture.isAfter(departure.plusSeconds(60L*Integer.parseInt(duration.getText().trim())))) {
                    retTime.requestFocus();
                    throw new IllegalArgumentException("Return departure must be after outbound arrival.");
                }
                RideDraft draft=new RideDraft(UUID.randomUUID().toString(),from.getValue().id(),to.getValue().id(),trip?title.getText().trim():null,departure,Integer.parseInt(duration.getText().trim()),returnDeparture,returnDeparture==null?null:Integer.parseInt(retDuration.getText().trim()),meet.getText().trim(),returnDeparture==null?null:returnMeet.getText().trim(),vehicle.getValue(),capacity.getValue(),new java.math.BigDecimal(cost.getText().trim()).movePointRight(2).longValueExact(),notes.getText().trim(),arranged.isSelected(),trip,coverBytes[0],coverMime[0],inviteBoxes.stream().filter(CheckBox::isSelected).map(c->(Long)c.getUserData()).toList());
                publish.setDisable(true);
                publish.setText("Publishing…");
                d.getDialogPane().lookupButton(ButtonType.CANCEL).setDisable(true);
                d.setOnCloseRequest(event -> { if (publish.isDisable()) event.consume(); });
                long hostId=user.id();
                work.submit(() -> {
                    try {
                        rides.publish(hostId,draft);
                        Platform.runLater(() -> {
                            publish.setDisable(false);
                            d.close();
                            show("My Journeys");
                            toast("Your ride is published.");
                        });
                    } catch (Exception failure) {
                        Platform.runLater(() -> {
                            publish.setDisable(false);publish.setText("Publish ride");
                            d.getDialogPane().lookupButton(ButtonType.CANCEL).setDisable(false);
                            validation.setText(errorMessage(failure));validation.setVisible(true);validation.setManaged(true);
                        });
                    }
                });
            } catch(Exception x) {
                validation.setText(errorMessage(x));validation.setVisible(true);validation.setManaged(true);
            }
        }); d.showAndWait();
    }
    private void detail(long id) {
        load(()->{ Ride ride=rides.get(id); String status=displayService.forRides(List.of(ride),user.id()).get(id).myStatus(); List<RideService.Participant> people=ride.hostId()==user.id() || "CONFIRMED".equals(status) ? rides.participants(id,user.id()) : List.of(); Map<Long,String> contacts=ride.hostId()==user.id() || "CONFIRMED".equals(status)?rides.visibleContacts(id,user.id()):Map.of();Map<Long,Long> finalShares=ride.status()==RideStatus.COMPLETED && ride.actualPaisa()!=null && (ride.hostId()==user.id() || "CONFIRMED".equals(status))?rides.completedFareShares(id,user.id()):Map.of();return new DetailData(ride,people,rides.invitations(user.id(),true),status,displayService.forRides(List.of(ride),user.id()).get(id),contacts,finalShares); },this::detailPage);
    }
    private record DetailData(Ride ride,List<RideService.Participant> people,List<RideService.Invitation> sent,String myStatus,RideDisplayService.Display display,Map<Long,String> contacts,Map<Long,Long> finalShares) {}
    private void detailPage(DetailData d) {
        Ride r=d.ride(); if(r==null) return;
        if(r.plannedTrip()) { tripDetailPage(d); return; }
        Dialog<ButtonType> dialog=new Dialog<>();style(dialog);dialog.initOwner(stage);dialog.setTitle(r.plannedTrip()?"Trip details":"Ride details");dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        VBox body=stack(14);body.setPadding(new Insets(8));
        body.getChildren().add(label("Hosted by "+d.display().hostName(),"meta"));
        body.getChildren().addAll(label(r.title()!=null&&!r.title().isBlank()?r.title():place(r.originId())+" → "+place(r.destinationId()),"heading"),label(place(r.originId())+(r.returnDeparture()!=null?" ⇄ ":" → ")+place(r.destinationId()),"section-title"),label("Outbound · "+dateTime(r.departure()),"meta"));
        if(r.returnDeparture()!=null)body.getChildren().add(label("Return · "+dateTime(r.returnDeparture()),"meta"));
        body.getChildren().addAll(label("Meeting point: "+r.meetingPoint()),label("Transport: "+r.transport()),label("Estimated total: "+money(r.estimatedPaisa()),"money"),label(r.notes()==null?"":r.notes(),"sub"),label("Participants","section-title"));
        HBox seatRow=new HBox(8);seatRow.setAlignment(Pos.CENTER);for(int i=0;i<r.capacity();i++){VBox seat=seat(i==0?"Host":i<r.confirmedCount()?"Joined":"Open");seat.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(seat,Priority.ALWAYS);seatRow.getChildren().add(seat);}body.getChildren().add(seatRow);
        int fareCount=r.confirmedCount()+("CONFIRMED".equals(d.myStatus())?0:1);VBox farePanel=card(row(coinTile(),stack(3,label("Your estimated share","meta"),label(share(r.estimatedPaisa(),fareCount)+" /person","money")),space(),label(Fares.savingsPercent(fareCount)+"% ↓","savings")));farePanel.getStyleClass().add("fare");body.getChildren().add(farePanel);
        if(r.status()==RideStatus.COMPLETED && d.finalShares().containsKey(user.id()))body.getChildren().add(label("Your final share: "+money(d.finalShares().get(user.id())),"money"));
        for(var p:d.people()) {
            HBox line=row(avatar(p.name(),34),label(p.name()+" · "+p.status()+(d.contacts().containsKey(p.userId())?" · "+d.contacts().get(p.userId()):""),"field-label"),space());
            if(r.hostId()==user.id() && p.status().equals("PENDING")) line.getChildren().addAll(button("Decline",null,()->{dialog.close();act(()->rides.respondRequest(r.id(),user.id(),p.userId(),false));}),button("Approve","primary",()->{dialog.close();act(()->rides.respondRequest(r.id(),user.id(),p.userId(),true));}));
            if(r.hostId()==user.id() && p.status().equals("CONFIRMED") && p.userId()!=user.id()) line.getChildren().add(button("Remove","danger",()->{dialog.close();act(()->rides.leaveOrRemove(r.id(),user.id(),p.userId(),"Removed by host"));}));
            body.getChildren().add(line);
        }
        if(r.hostId()==user.id())for(var invite:d.sent())if(invite.rideId()==r.id() && invite.status().equals("PENDING"))body.getChildren().add(row(label("Invitation to student #"+invite.recipientId(),"meta"),space(),button("Revoke",null,()->{dialog.close();act(()->rides.revokeInvitation(invite.id(),user.id()));})));
        HBox actions=row();
        if(r.status()==RideStatus.OPEN) {
            boolean recruiting=r.departure().isAfter(Instant.now());
            if(r.hostId()==user.id()) {
                if(recruiting)actions.getChildren().addAll(button("Invite",null,()->{dialog.close();inviteDialog(r);}),button("Edit",null,()->{dialog.close();editDialog(r);}));
                if(!recruiting)actions.getChildren().add(button("Start","primary",()->{dialog.close();act(()->rides.start(r.id(),user.id()));}));
                actions.getChildren().add(button("Cancel","danger",()->{dialog.close();act(()->rides.cancel(r.id(),user.id()));}));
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
            actions.getChildren().add(button("Cancel","danger",()->{dialog.close();act(()->rides.cancel(r.id(),user.id()));}));
        }
        body.getChildren().add(actions);
        ScrollPane sc=new ScrollPane(body);sc.setFitToWidth(true);smoothScroll(sc);sc.setPrefViewportWidth(690);sc.setPrefViewportHeight(600);dialog.getDialogPane().setContent(sc);dialog.showAndWait();
    }
    private void tripDetailPage(DetailData d) {
        Ride r=d.ride();if(workspaceScroll!=null)workspaceScroll.setVvalue(0);content.getChildren().clear();double horizontal=stage.getWidth()<1100?32:56;content.setPadding(new Insets(30,horizontal,48,horizontal));crumb.setText(page+" / Details");
        content.getChildren().add(button("← Back to "+page,null,()->show(page)));
        VBox header=card();header.setPadding(Insets.EMPTY);
        StackPane cover=new StackPane();cover.prefHeightProperty().bind(header.widthProperty().divide(4.2));cover.setStyle("-fx-background-color:linear-gradient(to bottom right,#143d40,#246a66,#5c9890);-fx-background-radius:15 15 0 0;");
        byte[] bytes=d.display().cover();
        if(bytes!=null) {ImageView image=new ImageView(new Image(new java.io.ByteArrayInputStream(bytes)));image.fitHeightProperty().bind(header.widthProperty().divide(4.2));image.fitWidthProperty().bind(header.widthProperty());image.setPreserveRatio(false);cropCover(image,4.2);cover.getChildren().add(image);javafx.scene.shape.Rectangle clip=new javafx.scene.shape.Rectangle();clip.widthProperty().bind(cover.widthProperty());clip.heightProperty().bind(cover.heightProperty());clip.setArcWidth(30);clip.setArcHeight(30);cover.setClip(clip);}
        else {Label coverTitle=label(r.title()==null?place(r.originId())+" → "+place(r.destinationId()):r.title(),"heading");coverTitle.setStyle("-fx-text-fill:white;");cover.getChildren().add(coverTitle);decorateCover(cover);}
        if(r.hostId()==user.id()&&r.status()==RideStatus.OPEN&&r.departure().isAfter(Instant.now())) {Button edit=button("Change cover",null,()->coverDialog(r));StackPane.setAlignment(edit,Pos.BOTTOM_LEFT);StackPane.setMargin(edit,new Insets(12));cover.getChildren().add(edit);if(bytes!=null){Button remove=button("Remove cover",null,()->act(()->rides.setCover(r.id(),user.id(),null,null)));StackPane.setAlignment(remove,Pos.BOTTOM_RIGHT);StackPane.setMargin(remove,new Insets(12));cover.getChildren().add(remove);}}
        header.getChildren().add(cover);
        VBox text=stack(10,label(dateTime(r.departure())+(r.returnDeparture()==null?" · One-way trip":" · Round trip"),"eyebrow"),label(r.title()==null?place(r.originId())+" → "+place(r.destinationId()):r.title(),"heading"),label(place(r.originId())+(r.returnDeparture()==null?" → ":" ⇄ ")+place(r.destinationId()),"section-title"),row(avatar(d.display().hostName(),36),label("Hosted by "+d.display().hostName(),"field-label"),space(),label(transportName(r.transport()),"vehicle")));if(r.title()==null || r.title().isBlank())text.getChildren().remove(2);text.setPadding(new Insets(18,22,20,22));header.getChildren().add(text);content.getChildren().add(header);
        VBox left=stack(15);left.setMinWidth(0);
        VBox schedule=card(label("Journey schedule","section-title"),row(icon("arrow",21),stack(4,label("OUTBOUND","eyebrow"),label(place(r.originId())+" → "+place(r.destinationId()),"field-label"),label(dateTime(r.departure()),"meta"),label("Meeting point: "+r.meetingPoint(),"meta"))));
        if(r.returnDeparture()!=null) schedule.getChildren().add(row(icon("calendar",21),stack(4,label("RETURN","eyebrow"),label(place(r.destinationId())+" → "+place(r.originId()),"field-label"),label(dateTime(r.returnDeparture()),"meta"),label("Meeting point: "+r.returnMeetingPoint(),"meta"))));
        left.getChildren().addAll(schedule,card(label("About this trip","section-title"),label(r.notes()==null||r.notes().isBlank()?"Share the transportation expense with confirmed participants.":r.notes(),"sub")));
        VBox participants=card(label("Participants","section-title"));
        for(var p:d.people()) {HBox line=row(avatar(p.name(),34),label(p.name()+" · "+p.status()+(d.contacts().containsKey(p.userId())?" · "+d.contacts().get(p.userId()):""),"field-label"),space());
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
        boolean member="CONFIRMED".equals(d.myStatus());int count=r.confirmedCount()+(member?0:1);int saved=Fares.savingsPercent(count);
        VBox fare=stack(9,row(coinTile(),stack(1,label(member?"Current share":"Your share if accepted","meta"),row(label(share(r.estimatedPaisa(),count),"money"),label("/person","meta"))),space(),label(saved+"% ↓","savings")));fare.getStyleClass().add("fare");
        StackPane track=new StackPane();track.getStyleClass().add("track");track.setMinHeight(5);track.setMaxHeight(5);Region fill=new Region();fill.getStyleClass().add("track-fill");fill.setMaxWidth(Region.USE_PREF_SIZE);fill.prefWidthProperty().bind(track.widthProperty().multiply(saved/100.0));StackPane.setAlignment(fill,Pos.CENTER_LEFT);track.getChildren().add(fill);fare.getChildren().add(track);right.getChildren().add(fare);right.getChildren().add(label("Fare may change as participants join or leave.","meta"));
        if(r.status()==RideStatus.COMPLETED && d.finalShares().containsKey(user.id()))right.getChildren().add(label("Your final share: "+money(d.finalShares().get(user.id())),"money"));
        if(r.status()==RideStatus.OPEN) {
            boolean recruiting=r.departure().isAfter(Instant.now());
            if(r.hostId()==user.id()) {
                if(recruiting)right.getChildren().addAll(button("Invite from My Circle","primary",()->inviteDialog(r)),button("Edit trip",null,()->editDialog(r)));
                if(!recruiting)right.getChildren().add(button("Start journey","primary",()->act(()->rides.start(r.id(),user.id()))));
                right.getChildren().add(button("Cancel ride","danger",()->act(()->rides.cancel(r.id(),user.id()))));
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
            right.getChildren().addAll(button("Complete journey","primary",()->actualFareDialog(r)),button("Cancel","danger",()->act(()->rides.cancel(r.id(),user.id()))));
        }
        FlowPane columns=new FlowPane(16,16,left,right);
        var narrow=columns.widthProperty().lessThan(850);
        left.prefWidthProperty().bind(javafx.beans.binding.Bindings.when(narrow)
                .then(columns.widthProperty()).otherwise(columns.widthProperty().subtract(16).multiply(.56)));
        right.prefWidthProperty().bind(javafx.beans.binding.Bindings.when(narrow)
                .then(columns.widthProperty()).otherwise(columns.widthProperty().subtract(16).multiply(.44)));
        columns.setAlignment(Pos.TOP_LEFT);content.getChildren().add(columns);
    }
    private void coverDialog(Ride r) {
        FileChooser chooser=new FileChooser();chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JPEG or PNG","*.jpg","*.jpeg","*.png"));File file=chooser.showOpenDialog(stage);
        if(file!=null) {String mime=file.getName().toLowerCase().endsWith(".png")?"image/png":"image/jpeg";long uid=user.id();load(()->{try{rides.setCover(r.id(),uid,Files.readAllBytes(file.toPath()),mime);return true;}catch(java.io.IOException ex){throw new IllegalStateException(ex);}},done->show(page));}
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
            ChoiceDialog<CircleService.Student> d=new ChoiceDialog<>(null,friends);style(d);d.initOwner(stage);d.setTitle("Invite from My Circle");d.setHeaderText("Invitations do not reserve seats.");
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
        HBox hero=row();hero.getStyleClass().add("hero");hero.setMinHeight(286);
        Label heroTitle=label("Good journeys\nstart together.","heading");heroTitle.setStyle("-fx-font-size:36px;-fx-text-fill:white;");
        VBox copy=stack(13,label("A BETTER WAY TO GET THERE","eyebrow"),heroTitle,label("Find familiar faces, share a ride and make every journey more affordable.","sub"),button("Find a ride today →",null,()->show("Instant")));
        copy.setMaxWidth(440);hero.getChildren().addAll(copy,space());
        ImageView art=new ImageView(new Image(new File("reference/assets/home-hero.png").toURI().toString()));art.setFitWidth(340);art.setFitHeight(190);art.setPreserveRatio(true);art.visibleProperty().bind(stage.widthProperty().greaterThan(1100));art.managedProperty().bind(art.visibleProperty());hero.getChildren().add(art);content.getChildren().add(hero);
        HBox tiles=row(tile("zap","Instant","Travel today","Find or host a same-day ride.","Instant"),tile("calendar","Trips","Plan ahead","Share a journey in the next 30 days.","Trips"),tile("users","My Circle","Travel with your people","Find and invite familiar companions.","My Circle"));
        for(Node node:tiles.getChildren()) HBox.setHgrow(node,Priority.ALWAYS);content.getChildren().add(tiles);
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
        FlowPane lower=new FlowPane(16,16,left,right);left.prefWidthProperty().bind(javafx.beans.binding.Bindings.when(stage.widthProperty().lessThan(1100)).then(content.widthProperty().subtract(64)).otherwise(content.widthProperty().subtract(64).multiply(.607)));right.prefWidthProperty().bind(javafx.beans.binding.Bindings.when(stage.widthProperty().lessThan(1100)).then(content.widthProperty().subtract(64)).otherwise(content.widthProperty().subtract(64).multiply(.379)));content.getChildren().add(lower);
    }
    private VBox tile(String iconName,String title,String headline,String sub,String target) {
        VBox tile=card(icon(iconName,25),label(title,"section-title"),label(headline,"field-label"),label(sub,"meta"),label("Explore →","eyebrow"));tile.setMinHeight(200);tile.setOnMouseClicked(e->show(target));return tile;
    }
    private void journeys(JourneyData data) {
        displays=data.displays();content.getChildren().clear();content.getChildren().add(heading("My Journeys","Manage your hosted rides, joined journeys and requests.",null));
        HBox tabs=row();tabs.getStyleClass().add("tabs");for(String tab:List.of("Upcoming","Requests","History")) {Button button=button(tab,null,()->{journeyTab=tab;show(page);});if(tab.equals(journeyTab))button.getStyleClass().add("tab-active");tabs.getChildren().add(button);}content.getChildren().add(tabs);
        List<Ride> shown=data.rides().stream().filter(r->switch(journeyTab) {case "History"->r.status().isTerminal();case "Requests"->r.status()==RideStatus.OPEN && "PENDING".equals(displays.get(r.id()).myStatus());default->(r.status()==RideStatus.OPEN||r.status()==RideStatus.IN_PROGRESS) && !"PENDING".equals(displays.get(r.id()).myStatus());}).toList();
        if(shown.isEmpty()) {content.getChildren().add(card(label("No journeys in this section yet.","meta")));return;}
        TilePane grid=rideGrid();for(Ride ride:shown)grid.getChildren().add(rideCard(ride,false,true));content.getChildren().add(grid);
    }
    private void circlePage(CircleData data) {
        content.getChildren().clear();content.getChildren().add(heading("My Circle","Your personal network of preferred travel companions.",buttonWithIcon("plus","Find students","primary",this::findStudents)));
        HBox tabs=row();for(String tab:List.of("Connections","Incoming requests","Sent requests")) { Button b=button(tab,null,()->{circleTab=tab;show(page);});if(tab.equals(circleTab))b.getStyleClass().add("pill-green");tabs.getChildren().add(b); }content.getChildren().add(tabs);
        VBox panel=card();panel.setPadding(new Insets(20));content.getChildren().add(panel);
        if(circleTab.equals("Connections")) {
            panel.getChildren().add(row(label(data.connections().size()+" connections","section-title"),space(),button("Manage tags",null,()->manageTags(data.tags())),label("Private tags","pill","pill-green")));
            TextField search=text("Search your Circle...");panel.getChildren().add(search);
            HBox tags=row(button("All",tagId==null?"primary":null,()->{tagId=null;show(page);}));
            for(var t:data.tags())tags.getChildren().add(button(t.name(),Objects.equals(t.id(),tagId)?"primary":null,()->{tagId=t.id();show(page);}));
            panel.getChildren().add(tags);
            VBox list=stack(0); panel.getChildren().add(list);
            Runnable render=()->{ list.getChildren().clear();for(var p:data.connections()) if(p.name().toLowerCase().contains(search.getText().toLowerCase())) list.getChildren().add(row(avatar(p.name(),44),stack(3,label(p.name(),"field-label"),label(p.studentId(),"meta"),label(data.assignments().getOrDefault(p.id(),List.of()).stream().map(CircleService.Tag::name).reduce((a,b)->a+" · "+b).orElse("Friends"),"pill","pill-green")),space(),button("Edit tags",null,()->tagDialog(p)),button("Remove","danger",()->act(()->circle.cancelOrRemove(user.id(),p.id()))))); };
            search.textProperty().addListener((o,a,b)->render.run());render.run();
            panel.getChildren().add(label("Your tags are visible only to you. Connections can use their own labels for you.","meta"));
        } else {
            boolean incoming=circleTab.equals("Incoming requests");
            List<CircleService.ConnectionView> requests=data.requests().stream().filter(x->x.incoming()==incoming).toList();
            panel.getChildren().add(label(requests.size()+" "+circleTab.toLowerCase(),"section-title"));
            if(requests.isEmpty())panel.getChildren().add(label("No requests here.","meta"));
            for(var r:requests) { HBox line=row(avatar(r.otherName(),44),label(r.otherName(),"field-label"),space());
                if(incoming)line.getChildren().addAll(button("Decline",null,()->act(()->circle.respond(user.id(),r.otherId(),false,List.of()))),button("Accept","primary",()->tagDialog(r.otherId(),true)));
                else line.getChildren().add(button("Cancel",null,()->act(()->circle.cancelOrRemove(user.id(),r.otherId()))));
                panel.getChildren().add(line);
            }
        }
    }
    private void manageTags(List<CircleService.Tag> tags) {
        Dialog<ButtonType> d=new Dialog<>();style(d);d.initOwner(stage);d.setTitle("Private tags");d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        VBox body=stack(9);body.getChildren().add(button("＋ New tag","primary",()->{d.close();TextInputDialog input=new TextInputDialog();style(input);input.initOwner(stage);input.setTitle("New private tag");input.setHeaderText("Name your tag");input.showAndWait().ifPresent(name->act(()->circle.createTag(user.id(),name)));}));
        for(var tag:tags) body.getChildren().add(row(label(tag.name(),"field-label"),space(),button("Rename",null,()->{d.close();TextInputDialog input=new TextInputDialog(tag.name());style(input);input.initOwner(stage);input.setTitle("Rename tag");input.showAndWait().ifPresent(name->act(()->circle.renameTag(user.id(),tag.id(),name)));}),button("Delete","danger",()->{d.close();act(()->circle.deleteTag(user.id(),tag.id()));})));
        d.getDialogPane().setContent(body);d.showAndWait();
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
        content.getChildren().clear();countdowns.clear();content.getChildren().add(heading("Notifications","Invitations and activity from your travel network.",button("Mark all read",null,()->act(()->notices.markAllRead(user.id())))));
        boolean any=false;
        for(var invite:data.invitations()) if(invite.status().equals("PENDING")) {
            any=true;Ride ride=data.rides().get(invite.rideId());RideDisplayService.Display display=data.displays().get(invite.rideId());
            VBox panel=card();panel.setPadding(new Insets(20));HBox invitePill=row(icon("calendar",13),label("Trip invitation"));invitePill.getStyleClass().addAll("pill","pill-green");HBox top=row(invitePill,space(),label("Awaiting response","pill"));panel.getChildren().add(top);
            panel.getChildren().add(label(display.hostName()+" invited you","section-title"));panel.getChildren().add(label((ride.title()==null?place(ride.originId())+" → "+place(ride.destinationId()):ride.title())+" · "+dateTime(ride.departure())+" · "+share(ride.estimatedPaisa(),ride.confirmedCount()+1)+" estimated share","meta"));
            Button accept=button("Accept invitation","primary",()->act(()->rides.respondInvitation(invite.id(),user.id(),true)));
            if(invite.expires()!=null) {Label countdown=label("", "pill");countdown.setUserData(accept);countdowns.put(countdown,invite.expires().isBefore(ride.departure())?invite.expires():ride.departure());panel.getChildren().add(countdown);}
            panel.getChildren().add(row(accept,button("Decline",null,()->act(()->rides.respondInvitation(invite.id(),user.id(),false))),button("View ride",null,()->detail(ride.id()))));content.getChildren().add(panel);
        }
        for(var notice:data.notices()) if(!notice.kind().equals("RIDE_INVITE") || data.invitations().stream().noneMatch(i->i.status().equals("PENDING")&&Objects.equals(i.rideId(),notice.rideId()))) {
            any=true;HBox line=row(icon(notice.connectionId()!=null?"users":"bell",20),stack(3,label(notice.connectionId()!=null?"New connection request":notice.message(),"field-label"),label(notice.message()+" · "+dateTime(notice.created()),"meta")),space());
            if(notice.rideId()!=null)line.getChildren().add(button("View ride",null,()->load(()->{notices.markRead(user.id(),notice.id());return true;},done->detail(notice.rideId()))));
            else if(notice.connectionId()!=null)line.getChildren().add(button("Review","primary",()->load(()->{notices.markRead(user.id(),notice.id());return true;},done->show("My Circle"))));
            if(!notice.read())line.getChildren().add(button("Mark read",null,()->act(()->notices.markRead(user.id(),notice.id()))));content.getChildren().add(card(line));
        }
        if(!any)content.getChildren().add(card(label("No notifications yet.","meta")));
    }
    private void profilePage() {
        content.getChildren().clear();content.getChildren().add(heading("Profile","Your verified campus account.",null));
        TextField name=text("Full name"),contact=text("Optional contact"),studentId=text("Student ID");name.setText(user.name());contact.setText(user.contact());studentId.setText(user.studentId());studentId.setEditable(false);
        VBox panel=card();panel.setPadding(new Insets(20));
        panel.getChildren().add(row(avatar(user.name(),44),stack(3,label(user.name(),"section-title"),label("Verified campus account · "+user.email(),"meta"))));
        HBox fields=row(field("Name",name),field("Student ID",studentId));for(Node node:fields.getChildren())HBox.setHgrow(node,Priority.ALWAYS);panel.getChildren().addAll(fields,field("Contact information",contact),row(icon("lock",16),label("Contact sharing is consent-based for each confirmed ride.","meta")));
        panel.getChildren().add(button("Save changes","primary",()->{String updatedName=name.getText(),updatedContact=contact.getText();long uid=user.id();load(()->{auth.updateProfile(uid,updatedName,updatedContact);return auth.getUser(uid);},u->{user=u;show("Profile");});}));content.getChildren().add(panel);
        PasswordField old=new PasswordField(),fresh=new PasswordField();VBox pass=card(label("Change password","section-title"),field("Current password",old),field("New password",fresh),button("Change password",null,()->{String oldPassword=old.getText(),newPassword=fresh.getText();long uid=user.id();act(()->auth.changePassword(uid,oldPassword,newPassword));}));pass.setMaxWidth(650);content.getChildren().add(pass);
        content.getChildren().add(button("Sign out","danger",()->{if(poll!=null)poll.stop();user=null;loginPage(false);}));
    }

}
