package com.sibcraft.creeperborn;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import com.sibcraft.creeperborn.client.*;
public final class MultiplayerClient implements ClientModInitializer {
 private int brushScreenTicks;
 private boolean sawWaterWhip, requestedFruitRespawn;
 private boolean sawBrushLadder;
 private int lastWildStage=-1;private boolean sawWildMotion;
 private int dragonBody=-1;private org.joml.Vector3f dragonStart;
 private boolean sawLuffyChest,sawLuffyFurnace;
 private int stage,peer,tick,total,retry,blocked,exitTicks,clawSeen=-1;private boolean testedFox,clawCaptured,cloneBombSeen,windupBaseSeen,windupGearSeen;private boolean connecting,wasConnected;
 @SuppressWarnings("unchecked") private org.joml.Vector3f translation(net.minecraft.world.entity.Display d)throws Exception{for(var f:net.minecraft.world.entity.Display.class.getDeclaredFields())if(java.lang.reflect.Modifier.isStatic(f.getModifiers())&&f.getName().contains("TRANSLATION")&&net.minecraft.network.syncher.EntityDataAccessor.class.isAssignableFrom(f.getType())){f.setAccessible(true);return new org.joml.Vector3f(d.getEntityData().get((net.minecraft.network.syncher.EntityDataAccessor<org.joml.Vector3f>)f.get(null)));}throw new AssertionError("Display translation accessor missing");}
 private void testBrushScreen(net.minecraft.client.Minecraft client, BrushScreen screen) throws ReflectiveOperationException {
  brushScreenTicks++;
  if(screen.getTitle().getString().contains("Canvas") && brushScreenTicks==3){
   int width=client.getWindow().getGuiScaledWidth(),height=client.getWindow().getGuiScaledHeight();
   int w=Math.min(width-12,438);
   int cell=Math.clamp(Math.min((height-61)/BrushDrawing.SIZE,(w-121)/BrushDrawing.SIZE),2,8);
   int left=(width-w)/2,top=Math.max(23,(height-cell*BrushDrawing.SIZE-26)/2);
   for(var child:screen.children())if(child instanceof net.minecraft.client.gui.components.EditBox box)box.setValue("Gold ladder");
   byte[] pixels=BrushRegression.ladder().pixels();
   for(int i=0;i<pixels.length;i++)if(pixels[i]>0){
    var click=new net.minecraft.client.input.MouseButtonEvent(left+(i%BrushDrawing.SIZE)*cell+1,top+(i/BrushDrawing.SIZE)*cell+1,new net.minecraft.client.input.MouseButtonInfo(1,0));
    if(!screen.mouseClicked(click,false))throw new AssertionError("Brush canvas did not accept a pixel");
    screen.mouseReleased(click);
   }
  }
  if(brushScreenTicks==6){
   String key=screen.getTitle().getString().contains("Canvas")?"Save drawing":"Hold C";
   for(var child:screen.children())if(child instanceof net.minecraft.client.gui.components.Button button&&button.getMessage().getString().startsWith(key)){
    var click=new net.minecraft.client.input.MouseButtonEvent(button.getX()+3,button.getY()+3,new net.minecraft.client.input.MouseButtonInfo(1,0));
    if(!screen.mouseClicked(click,false))throw new AssertionError("Brush GUI did not accept "+key);
    screen.mouseReleased(click);
    var notice=BrushScreen.class.getDeclaredField("notice");
    notice.setAccessible(true);
    System.out.println("BRUSH_NATIVE_CLICK "+key+" active="+button.active+" at="+click.x()+","+click.y()
        +" gui="+client.getWindow().getGuiScaledWidth()+"x"+client.getWindow().getGuiScaledHeight()+" notice="+notice.get(screen));
    return;
   }
   throw new AssertionError("Brush GUI could not find "+key);
  }
  if(brushScreenTicks==30&&screen.getTitle().getString().contains("Sketchbook"))client.gui.setScreen(null);
  if(brushScreenTicks==100){
   var notice=BrushScreen.class.getDeclaredField("notice");
   notice.setAccessible(true);
   throw new AssertionError("Brush screen stayed open: "+screen.getTitle().getString()+" / "+notice.get(screen));
  }
 }
 public void onInitializeClient(){if(!Boolean.getBoolean("creeperborn.multiplayer"))return;ClientPlayNetworking.registerGlobalReceiver(MultiplayerProbe.TYPE,(p,ctx)->{if(p.stage()!=stage){stage=p.stage();tick=0;}peer=p.peer();});
  ClientTickEvents.END_CLIENT_TICK.register(c->{try{if(stage==9){exitTicks++;if(exitTicks==1&&ClientPlayNetworking.canSend(MultiplayerProbe.TYPE))ClientPlayNetworking.send(new MultiplayerProbe(2,9,peer,0,0,0,0,0,0,0,0,0,0,0,0,0));if(exitTicks>=10){System.out.println("CREEPERBORN_NATIVE_MULTIPLAYER_CLIENT_PASSED");c.stop();System.exit(0);}return;}total++;if(connecting&&!wasConnected&&stage==0&&c.gui.screen()!=null&&c.gui.screen().getClass().getSimpleName().equals("DisconnectedScreen"))throw new AssertionError("Native multiplayer login rejected; see dedicated server log");if(total>9000)throw new AssertionError("Native multiplayer client timed out");if(c.player==null||c.level==null||c.getConnection()==null){if(wasConnected){wasConnected=false;connecting=false;retry=60;}if(retry>0){retry--;return;}if(!connecting&&total>40&&c.gui.overlay()==null){connecting=true;ConnectScreen.startConnecting(new TitleScreen(),c,ServerAddress.parseString("127.0.0.1:25575"),new ServerData("Creeperborn CI","127.0.0.1:25575",ServerData.Type.OTHER),false,null);}return;}wasConnected=true;
   if (stage == MultiplayerProbe.FRUIT_RESPAWN_STAGE && c.player.isDeadOrDying() && !requestedFruitRespawn) {
    requestedFruitRespawn = true;
    c.player.respawn();
   }
   if(stage==MultiplayerProbe.BRUSH_STAGE&&c.gui.screen() instanceof BrushScreen brush){testBrushScreen(c,brush);return;}brushScreenTicks=0;if((stage==28||stage==29)&&c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>){if(c.player.containerMenu instanceof net.minecraft.world.inventory.ChestMenu)sawLuffyChest=true;if(c.player.containerMenu instanceof net.minecraft.world.inventory.FurnaceMenu)sawLuffyFurnace=true;c.player.closeContainer();}if(c.gui.screen()!=null||c.gui.overlay()!=null){blocked++;if(blocked%100==0)System.out.println("MULTIPLAYER_CLIENT_WAIT stage="+stage+" screen="+(c.gui.screen()==null?"none":c.gui.screen().getClass().getSimpleName())+" overlay="+(c.gui.overlay()==null?"none":c.gui.overlay().getClass().getSimpleName()));if(blocked>1200)throw new AssertionError("Native client gameplay screen remained blocked: "+(c.gui.screen()==null?"none":c.gui.screen().getClass().getSimpleName()));return;}blocked=0;tick++;
   c.options.keyDown.setDown(false);c.options.keyUp.setDown(false);c.options.keyRight.setDown(false);c.options.keyJump.setDown(false);c.options.keyAttack.setDown(false);c.options.keyUse.setDown(false);c.options.keyShift.setDown(false);
   if(stage==1||stage==5||stage==8){if(tick<70){c.player.setYRot(0);c.player.setXRot(0);c.options.keyUp.setDown(tick>15);c.options.keyJump.setDown(tick>15&&tick<35);}else if(tick<100){c.player.setYRot(35);c.options.keyUp.setDown(true);}else{c.player.setYRot(0);c.player.setXRot(0);}}
   if(stage==8&&(ZoanVisuals.flags(c.player.getId())&15)==9)c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
   if(stage==12&&(LuffyVisuals.flags(c.player.getId())&1)!=0)c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
   if(stage==8&&tick==130||stage==10&&tick==70||stage==12&&tick==90)net.minecraft.client.Screenshot.grab(c.gameDirectory,"fruit-stage-"+stage+".png",c.gameRenderer.mainRenderTarget(),1,message->{});
   if(stage>=21&&stage<=23){boolean owner=(ZoanVisuals.flags(c.player.getId())&3)==1;c.player.setYRot(owner?0:90);c.player.setXRot(owner?-10:-15);if(!owner&&c.level.getEntity(peer)!=null){var target=c.level.getEntity(peer).position().add(0,2.5,0).subtract(c.player.getEyePosition());c.player.setYRot((float)Math.toDegrees(Math.atan2(-target.x,target.z)));c.player.setXRot((float)-Math.toDegrees(Math.atan2(target.y,target.horizontalDistance())));}c.options.setCameraType(owner&&tick<85?net.minecraft.client.CameraType.THIRD_PERSON_FRONT:net.minecraft.client.CameraType.FIRST_PERSON);if(owner)c.options.keyUp.setDown(tick>40&&tick<50);if(tick==75){boolean charge=false;for(var e:c.level.entitiesForRendering())if(e.getCustomName()!=null&&e.getCustomName().getString().endsWith("|charge")&&CelestialRenderer.kind(e.getCustomName().getString())>=44)charge=true;if(!charge)throw new AssertionError("Native client did not receive Rasengan charge at tier "+(stage-20));net.minecraft.client.Screenshot.grab(c.gameDirectory,"rasengan-tier-"+(stage-20)+".png",c.gameRenderer.mainRenderTarget(),1,message->{});}if(owner&&tick==93)net.minecraft.client.Screenshot.grab(c.gameDirectory,"rasengan-first-person-"+(stage-20)+".png",c.gameRenderer.mainRenderTarget(),1,message->{});}
   if(stage==24){boolean owner=(ZoanVisuals.flags(c.player.getId())&3)==1;c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);c.player.setYRot(owner?0:20);c.player.setXRot(0);for(var e:c.level.entitiesForRendering())if(e.getCustomName()!=null&&e.getCustomName().getString().startsWith("cb_celestial_28|")&&e.getCustomName().getString().contains("|clone:"))cloneBombSeen=true;if(tick==75)net.minecraft.client.Screenshot.grab(c.gameDirectory,"fox-clone-combat.png",c.gameRenderer.mainRenderTarget(),1,message->{});if(tick==130&&!cloneBombSeen)throw new AssertionError("Native client never received a clone mini Beast Bomb");}
   if(stage==20&&(ZoanVisuals.flags(c.player.getId())&15)==9)c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
   if(stage==25&&testedFox&&tick>=15){if((ZoanVisuals.flags(c.player.getId())&15)!=9||c.options.getCameraType()!=net.minecraft.client.CameraType.FIRST_PERSON)throw new AssertionError("Leaving full Nine-Tails must restore the original first-person view");if(tick==25)net.minecraft.client.Screenshot.grab(c.gameDirectory,"fox-exit-first-person.png",c.gameRenderer.mainRenderTarget(),1,message->{});}
   if(stage==26||stage==27){boolean owner=c.player.getName().getString().equals("LanAlpha");c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);if(owner){c.player.setYRot(tick*.6f);c.player.setXRot((float)Math.sin(tick*.06)*20);c.options.keyShift.setDown(true);c.options.keyDown.setDown(tick>20&&tick<65);}else if(c.level.getEntity(peer)!=null){var dir=c.level.getEntity(peer).position().add(0,1.5,0).subtract(c.player.getEyePosition());c.player.setYRot((float)Math.toDegrees(Math.atan2(-dir.x,dir.z)));c.player.setXRot((float)-Math.toDegrees(Math.atan2(dir.y,dir.horizontalDistance())));}for(var e:c.level.entitiesForRendering())if(e.getCustomName()!=null&&e.getCustomName().getString().endsWith("|windup")){if(stage==26)windupBaseSeen=true;else windupGearSeen=true;boolean hidden=LuffyRenderer.hideWindup(e.getCustomName().getString(),c.player.getUUID(),true);if(hidden!=owner)throw new AssertionError("Rear wind-up visibility must protect the owner while preserving the remote animation");}if(tick==60)net.minecraft.client.Screenshot.grab(c.gameDirectory,"luffy-retreat-charge-"+stage+".png",c.gameRenderer.mainRenderTarget(),1,message->{});if(tick==130&&!(stage==26?windupBaseSeen:windupGearSeen))throw new AssertionError("Native client never received the moving punch wind-up");}
   if((stage==28||stage==29)&&c.player.getName().getString().equals("LanAlpha")){
    c.options.keyShift.setDown(true);
    if(tick==20){sawLuffyChest=false;sawLuffyFurnace=false;}
    if(tick==25||tick==45||tick==65){
     var pos=new net.minecraft.core.BlockPos(tick==25?-4:tick==45?-3:-5,tick==25?122:121,2);
     c.hitResult=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),net.minecraft.core.Direction.NORTH,pos,false);
     if(LuffyControls.attack(c)||LuffyControls.use(c))throw new AssertionError("Luffy must yield mouse buttons to a targeted block");
     var method=net.minecraft.client.Minecraft.class.getDeclaredMethod(tick==25?"startAttack":"startUseItem");method.setAccessible(true);method.invoke(c);
    }
    if(tick==80&&(!sawLuffyChest||!sawLuffyFurnace))throw new AssertionError("Luffy did not open both chest and furnace through native right-click, stage "+stage);
    if(tick==85||tick==135)net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD.getOrCreate(com.mojang.blaze3d.platform.InputConstants.KEY_B));
    if(tick==100){if(LuffyPowers.overrides(c.player))throw new AssertionError("B OFF must disable Luffy mouse interception");ClientPlayNetworking.send(new ControlPayload(0,0));}
    if(tick==120&&LuffyPowers.overrides(c.player))throw new AssertionError("A same-selection server reply must not re-enable combat");
    if(tick==155){
     c.hitResult=net.minecraft.world.phys.BlockHitResult.miss(c.player.getEyePosition().add(0,0,4),net.minecraft.core.Direction.NORTH,c.player.blockPosition());
     if(!LuffyControls.attack(c)||!LuffyControls.use(c))throw new AssertionError("B ON restores empty-hand Luffy combat in air");
     c.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
     if(LuffyControls.attack(c)||LuffyControls.use(c))throw new AssertionError("Held tools retain vanilla mouse controls");
     c.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,net.minecraft.world.item.ItemStack.EMPTY);
     c.player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
     if(LuffyControls.use(c))throw new AssertionError("Offhand shields retain right-click");
     c.player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,net.minecraft.world.item.ItemStack.EMPTY);
    }
   }
   if(stage==33&&tick==15)for(var e:c.level.entitiesForRendering())if(e.getCustomName()!=null&&(e.getCustomName().getString().startsWith("cb_dragon_head|")||e.getCustomName().getString().startsWith("cb_dragon_visual|")||e.getCustomName().getString().equals("Three-Headed Dragon")))throw new AssertionError("Canceled dragon left a client-side actor");
   if(stage==34&&tick==25&&c.player.getName().getString().equals("LanAlpha")){for(var e:c.level.entitiesForRendering())if(e.getCustomName()!=null&&e.getCustomName().getString().equals("Creeperborn Test Boat")){c.hitResult=new net.minecraft.world.phys.EntityHitResult(e);if(LuffyControls.use(c)||LuffyControls.attack(c))throw new AssertionError("Rubber must yield ordinary mouse interaction to boats");var method=net.minecraft.client.Minecraft.class.getDeclaredMethod("startUseItem");method.setAccessible(true);method.invoke(c);}}
   if(stage==39&&c.player.getName().getString().equals("LanAlpha")){if(tick==40){String text=SelectionOverlay.help();if(!text.contains("Z ")||!text.contains("X ")||!text.contains("C "))throw new AssertionError("Holy Bag selection lost the fruit move list");for(var line:SelectionOverlay.lines(text,c.getWindow().getGuiScaledWidth()))if(c.font.width(line)>Math.min(520,c.getWindow().getGuiScaledWidth()-24))throw new AssertionError("Wrapped G selection clips the screen");net.minecraft.client.Screenshot.grab(c.gameDirectory,"g-moves-wrapped.png",c.gameRenderer.mainRenderTarget(),1,message->{});}if(tick==80)ClientPlayNetworking.send(new ControlPayload(5,0));if(tick==90)ClientPlayNetworking.send(new ControlPayload(6,0));}
   if(stage==40&&c.player.getName().getString().equals("LanAlpha")){c.player.setYRot(0);c.player.setXRot(0);c.options.keyUp.setDown(tick>15&&tick<100);if(tick==140&&!c.level.hasChunkAt(c.player.blockPosition()))throw new AssertionError("Glint outran its streamed client chunks");}
   if(stage==42){boolean owner=c.player.getName().getString().equals("LanAlpha");c.player.setYRot(owner?0:180);c.player.setXRot(0);if(owner){c.options.setCameraType(tick<150?net.minecraft.client.CameraType.THIRD_PERSON_FRONT:net.minecraft.client.CameraType.FIRST_PERSON);c.options.keyUp.setDown(tick>150&&tick<300);c.options.keyJump.setDown(tick>150&&tick<170);}if(tick==40){int id=owner?c.player.getId():peer;if((GasVisuals.flags(id)&3)!=3)throw new AssertionError("Gas Body and Poison Veil must synchronize to owner and observer");}if(tick==105||tick==125)net.minecraft.client.Screenshot.grab(c.gameDirectory,"gas-body-clouds-"+tick+".png",c.gameRenderer.mainRenderTarget(),1,message->{});if(tick==320&&!c.level.hasChunkAt(c.player.blockPosition()))throw new AssertionError("Gas Body outran streamed client chunks");}
   if(stage==41){if(tick==40&&(GasVisuals.flags(c.player.getId())!=0||GasVisuals.flags(peer)!=0))throw new AssertionError("Gas form flags remained after switching to another fruit");c.player.setYRot(0);c.player.setXRot(0);c.options.keyUp.setDown(tick>20&&tick<230);c.options.keyJump.setDown(c.player.getName().getString().equals("LanAlpha")&&tick>15&&tick<40);if(tick==250&&!c.level.hasChunkAt(c.player.blockPosition()))throw new AssertionError("Magma or Ice outran streamed client chunks");}
   if(stage==37&&tick==50){int id=c.player.getName().getString().equals("LanAlpha")?c.player.getId():peer;if((ZoanVisuals.flags(id)&15)!=0||(LuffyVisuals.flags(id)&1)!=0)throw new AssertionError("Player reset must clear local and remote form visuals");if(c.player.getName().getString().equals("LanAlpha")&&(c.player.getAbilities().mayfly||LuffyPowers.overrides(c.player)||!c.player.getInventory().getItem(8).is(net.minecraft.world.item.Items.DIAMOND)))throw new AssertionError("Reset must synchronize ordinary controls and preserved inventory");}
   if(stage==36){c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);c.player.setXRot(25);if(tick==40){var model=c.player.getMainHandItem().get(net.minecraft.core.component.DataComponents.ITEM_MODEL);if(model==null||!model.getPath().equals("holy_bag")||!c.player.getMainHandItem().hasFoil())throw new AssertionError("White Holy Bag item model and glow must synchronize");net.minecraft.client.Screenshot.grab(c.gameDirectory,"holy-bag-white-glow.png",c.gameRenderer.mainRenderTarget(),1,message->{});}}
   if(stage==35){boolean owner=c.player.getName().getString().equals("LanAlpha");c.options.setCameraType(owner?net.minecraft.client.CameraType.THIRD_PERSON_FRONT:net.minecraft.client.CameraType.FIRST_PERSON);if(owner){c.player.setYRot(0);c.player.setXRot(0);}else if(c.level.getEntity(peer)!=null){var aim=c.level.getEntity(peer).position().add(0,1.5,0).subtract(c.player.getEyePosition());c.player.setYRot((float)Math.toDegrees(Math.atan2(-aim.x,aim.z)));c.player.setXRot((float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance())));}}
   if(stage==35&&tick==30&&c.player.getName().getString().equals("LanAlpha"))ClientPlayNetworking.send(new ControlPayload(4,0));
   if(stage==35&&tick==70){int id=c.player.getName().getString().equals("LanAlpha")?c.player.getId():peer;if((ZoanVisuals.flags(id)&3)!=1)throw new AssertionError("G must preserve Fox form for owner and observer");net.minecraft.client.Screenshot.grab(c.gameDirectory,"fox-form-after-g.png",c.gameRenderer.mainRenderTarget(),1,message->{});}
   if(stage==31||stage==32||stage==38){
    c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
    net.minecraft.world.phys.Vec3 focus=new net.minecraft.world.phys.Vec3(0,129,15);
    for(var e:c.level.entitiesForRendering())if(e.getCustomName()!=null&&e.getCustomName().getString().equals("Three-Headed Dragon")&&e.getBbWidth()>5)focus=e.position().add(0,4,0);
    var direction=focus.subtract(c.player.getEyePosition());c.player.setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));c.player.setXRot((float)-Math.toDegrees(Math.atan2(direction.y,direction.horizontalDistance())));
    if(stage==31&&tick==20){for(var e:c.level.entitiesForRendering())if(e instanceof net.minecraft.world.entity.Display.BlockDisplay d&&e.getCustomName()!=null&&e.getCustomName().getString().startsWith("cb_dragon_visual|")){dragonBody=e.getId();dragonStart=translation(d).add((float)d.getX(),(float)d.getY(),(float)d.getZ());break;}}
    if(stage==31&&tick==100){var e=c.level.getEntity(dragonBody);if(!(e instanceof net.minecraft.world.entity.Display d)||dragonStart==null||translation(d).add((float)d.getX(),(float)d.getY(),(float)d.getZ()).distance(dragonStart)<.2)throw new AssertionError("Dragon model must visibly move on both native clients");}
    if(tick==55)net.minecraft.client.Screenshot.grab(c.gameDirectory,stage==31?"three-headed-dragon.png":stage==38?"dragon-final-head.png":"dragon-severed-head.png",c.gameRenderer.mainRenderTarget(),1,message->{});
    if(tick==65){int heads=0,proxies=0;for(var e:c.level.entitiesForRendering()){if(e instanceof net.minecraft.world.entity.Display.ItemDisplay&&e.getCustomName()!=null&&e.getCustomName().getString().startsWith("cb_dragon_head|"))heads++;if(e.getType()==net.minecraft.world.entity.EntityTypes.SLIME&&e.isInvisible())proxies++;}
     if(heads!=(stage==31?3:stage==38?1:2)||proxies<(stage==38?2:3))throw new AssertionError("Dragon must synchronize independent head visuals and hitboxes: heads="+heads+" proxies="+proxies);
    }
   }
   if(stage==33&&tick==30&&c.player.getName().getString().equals("LanAlpha"))ClientPlayNetworking.send(new ControlPayload(4,0));
   if(stage==30){
    for(var e:c.level.entitiesForRendering())if(e instanceof net.minecraft.world.entity.monster.Creeper creeper){creeper.setYRot(180);creeper.yBodyRot=180;creeper.yBodyRotO=180;creeper.yHeadRot=180;creeper.yHeadRotO=180;}
    c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
    var direction=new net.minecraft.world.phys.Vec3(0,121.85,6).subtract(c.player.getEyePosition());
    c.player.setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));c.player.setXRot((float)-Math.toDegrees(Math.atan2(direction.y,direction.horizontalDistance())));
    if(tick==60){int badges=0;for(var entity:c.level.entitiesForRendering())if(entity instanceof net.minecraft.world.entity.monster.Creeper creeper&&!CreeperBadges.key(creeper.getCustomName()==null?"":creeper.getCustomName().getString()).isEmpty()){
     var renderer=(net.minecraft.client.renderer.entity.EntityRenderer<net.minecraft.world.entity.monster.Creeper,net.minecraft.client.renderer.entity.state.CreeperRenderState>)(Object)c.getEntityRenderDispatcher().getRenderer(creeper);
     var state=renderer.createRenderState();renderer.extractRenderState(creeper,state,0);
     var badge=(CreeperBadgeState)state;if(badge.creeperborn$badge().isEmpty()||badge.creeperborn$badgeItem().isEmpty()||state.nameTag!=null)throw new AssertionError("Special creeper must show its baked item badge and hide its name");badges++;
    }if(badges!=4)throw new AssertionError("Both native clients must track all four chest badge fixtures; saw "+badges);
    net.minecraft.client.Screenshot.grab(c.gameDirectory,"creeper-chest-icons.png",c.gameRenderer.mainRenderTarget(),1,message->{});}
   }
   if(stage==19){c.options.setCameraType(tick%100<50?net.minecraft.client.CameraType.FIRST_PERSON:net.minecraft.client.CameraType.THIRD_PERSON_BACK);c.player.setYRot(tick*.8f);c.player.setXRot((float)Math.sin(tick*.04)*20);}
   if(stage==10&&(ZoanVisuals.flags(c.player.getId())&15)==13){testedFox=true;if(tick>=5&&tick<=12&&c.options.getCameraType()!=net.minecraft.client.CameraType.THIRD_PERSON_BACK)throw new AssertionError("Full Fox must reveal its full body before head view");if(tick==8||tick==32)net.minecraft.client.Screenshot.grab(c.gameDirectory,"fox-reveal-"+tick+".png",c.gameRenderer.mainRenderTarget(),1,message->{});boolean visible=false;for(var e:c.level.entitiesForRendering())if(e.getCustomName()!=null&&e.getCustomName().getString().equals("cb_celestial_30|"+c.player.getUUID()))visible=true;if(visible&&clawSeen<0)clawSeen=tick;if(clawSeen>=0&&tick>=clawSeen+2&&!clawCaptured){net.minecraft.client.Screenshot.grab(c.gameDirectory,"fox-head-claw.png",c.gameRenderer.mainRenderTarget(),1,message->{});clawCaptured=true;}}
   if(stage==11&&tick==20&&testedFox&&c.options.getCameraType()!=net.minecraft.client.CameraType.FIRST_PERSON)throw new AssertionError("Fox cleanup must retain the restored first-person camera");
   if(stage==11&&tick==20&&testedFox&&!clawCaptured)throw new AssertionError("Full Fox owner never received the claw effect in head view");
   if(stage==10&&tick>55&&(ZoanVisuals.flags(c.player.getId())&15)==13&&c.options.getCameraType()!=net.minecraft.client.CameraType.FIRST_PERSON)throw new AssertionError("Native full Fox did not enter first-person head aiming");
   if(stage==10&&(ZoanVisuals.flags(c.player.getId())&3)==2){c.player.setYRot(0);c.player.setXRot(0);c.options.keyUp.setDown(tick>15&&tick<55);}
   if(stage>=12&&stage<=14&&(LuffyVisuals.flags(c.player.getId())&1)!=0)c.options.keyShift.setDown(true);
   if(stage==12&&(LuffyVisuals.flags(c.player.getId())&1)!=0){c.player.setYRot(0);c.player.setXRot(0);c.options.keyUse.setDown(tick>=15&&tick<65);}
   if(stage==13&&(LuffyVisuals.flags(c.player.getId())&1)==0)c.options.keyUp.setDown(tick<80);
   if(stage==14&&(LuffyVisuals.flags(c.player.getId())&1)!=0){c.player.setYRot(0);c.player.setXRot(0);c.options.keyUp.setDown(tick>15&&tick<55);}
   int wildPeer=0;
   if(stage>=43&&stage<=49){
    if(lastWildStage!=stage){lastWildStage=stage;sawWildMotion=false;}
    c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
    boolean owner=c.player.getName().getString().equals("LanAlpha");
    if(owner&&stage<49){
      c.player.setYRot(0);c.player.setXRot(0);
      c.options.keyUp.setDown(tick>=12&&tick<=45);
      if(stage==46)c.options.keyJump.setDown(tick>=12&&tick<=32);
    }
    if(c.level.getEntity(peer) instanceof net.minecraft.world.entity.player.Player other){
      wildPeer=WildPowers.flags(other);
      if(!owner&&stage<49&&WildPowers.form(other)==WildForm.values()[stage-43]){
        var aim=other.position().add(0,other.getBbHeight()/2,0).subtract(c.player.getEyePosition());
        c.player.setYRot((float)Math.toDegrees(Math.atan2(-aim.x,aim.z)));
        c.player.setXRot((float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance())));
        var avatar=(net.minecraft.client.renderer.entity.state.AvatarRenderState)c.getEntityRenderDispatcher().extractEntity(other,.5f);
        var animal=WildRenderer.extract(avatar,other,wildPeer);
        if(animal==null||animal.entityType!=WildPowers.form(other).type)throw new AssertionError("Remote Wild renderer lost its native animal");
        boolean moving=animal.walkAnimationSpeed>.08f;
        if(animal instanceof net.minecraft.client.renderer.entity.state.ParrotRenderState bird)
          moving=bird.pose==net.minecraft.client.model.animal.parrot.ParrotModel.Pose.FLYING&&bird.flapAngle>.15f;
        if(animal instanceof net.minecraft.client.renderer.entity.state.DolphinRenderState dolphin)
          moving=dolphin.isMoving;
        if(moving&&!sawWildMotion){
          sawWildMotion=true;
          net.minecraft.client.Screenshot.grab(c.gameDirectory,"wild-observer-"+WildPowers.form(other).name().toLowerCase(java.util.Locale.ROOT)+".png",c.gameRenderer.mainRenderTarget(),1,message->{});
        }
      }
      if(sawWildMotion)wildPeer|=256;
    }
   }
   if(stage==MultiplayerProbe.BRUSH_DISGUISE_STAGE&&tick==30){
    var wearer=c.player.getName().getString().equals("LanAlpha")?c.player:c.level.getEntity(peer);
    var original=c.getConnection().getPlayerInfo("LanBeta");
    if(!(wearer instanceof net.minecraft.client.player.AbstractClientPlayer painter) || original==null
            || !painter.getName().getString().equals("LanAlpha")
            || !((BrushDisguiseData)painter).creeperborn$brushSkin().equals(original.getProfile().id().toString())
            || !painter.getSkin().body().texturePath().equals(original.getSkin().body().texturePath()))
      throw new AssertionError("Both clients must see LanBeta's skin on the LanAlpha player");
   }
   if (stage == 2 && tick == 35 && c.player.getName().getString().equals("LanAlpha")) {
    net.minecraft.world.entity.Entity hitbox = null;
    for (var entity : c.level.entitiesForRendering()) {
     if (CelestialPowers.proxy(entity) && entity.getCustomName().getString().endsWith(c.player.getUUID().toString())) {
      hitbox = entity;
      break;
     }
    }
    if (hitbox == null) throw new AssertionError("Buddha hitboxes must be recognized on the client");
    var oldPosition = hitbox.position();
    var oldMotion = c.player.getDeltaMovement();
    // Network interpolation can leave the moving player's copy slightly ahead on the client.
    hitbox.setPos(c.player.getX(), c.player.getY(), c.player.getZ() + .5);
    c.player.push(hitbox);
    hitbox.push(c.player);
    hitbox.setPos(oldPosition.x, oldPosition.y, oldPosition.z);
    if (!oldMotion.equals(c.player.getDeltaMovement()))
     throw new AssertionError("A slightly offset Buddha hitbox must not push the player backward");
    System.out.println("CREEPERBORN_BUDDHA_CLIENT_NO_PROXY_DRIFT");
   }
   if (stage == MultiplayerProbe.FRUIT_USE_STAGE && tick == 25
           && c.player.getName().getString().equals("LanBeta")) {
    var chest = new net.minecraft.core.BlockPos(-9,121,3);
    if (!Relics.kind(c.player.getMainHandItem()).equals("fruit:phoenix"))
     throw new AssertionError("Fruit was not synchronized to the respawned client");
    c.hitResult = new net.minecraft.world.phys.BlockHitResult(
        new net.minecraft.world.phys.Vec3(-8.5,121.5,3), net.minecraft.core.Direction.NORTH, chest, false);
    var use = net.minecraft.client.Minecraft.class.getDeclaredMethod("startUseItem");
    use.setAccessible(true);
    use.invoke(c);
   }
   if (stage == MultiplayerProbe.SHACKLES_STAGE) {
    for (var entity : c.level.entitiesForRendering()) {
     if (entity.getCustomName() != null && entity.getCustomName().getString().startsWith("cb_water_1|")) sawWaterWhip = true;
    }
    if (c.player.getName().getString().equals("LanBeta")) {
     c.options.keyUp.setDown(tick > 5);
     c.options.keyJump.setDown(tick > 5);
    }
   }
   if (stage == MultiplayerProbe.PARASITE_JUMP_STAGE && c.player.getName().getString().equals("LanAlpha")) {
    c.options.keyJump.setDown(tick > 12 && tick < 17);
   }
   if(stage==MultiplayerProbe.BRUSH_FLIGHT_STAGE){
    boolean owner=c.player.getName().getString().equals("LanAlpha");
    if(owner){
     c.options.setCameraType(tick<59?net.minecraft.client.CameraType.THIRD_PERSON_BACK:net.minecraft.client.CameraType.FIRST_PERSON);
     c.player.setYRot(0);
     c.player.setXRot(tick<59?0:65);
     c.options.keyJump.setDown(tick>8&&tick<33);
     c.options.keyUp.setDown(tick>17&&tick<55);
    }else if(c.level.getEntity(peer)!=null){
     var direction=c.level.getEntity(peer).position().add(0,.5,0).subtract(c.player.getEyePosition());
     c.player.setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));
     c.player.setXRot((float)-Math.toDegrees(Math.atan2(direction.y,direction.horizontalDistance())));
    }
    if(tick==50){
     var wearer=owner?c.player:c.level.getEntity(peer);
     if(!(wearer instanceof BrushFootwearData boots) || !boots.creeperborn$leftShoe().endsWith("|left")
            || !boots.creeperborn$rightShoe().endsWith("|right") || wearer.getY()<124)
      throw new AssertionError("Both clients must keep the two painted boot models on the flying player");
     net.minecraft.client.Screenshot.grab(c.gameDirectory,"brush-shoes-in-flight.png",c.gameRenderer.mainRenderTarget(),1,message->{});
    }
   }
   if(stage==MultiplayerProbe.BRUSH_STAGE){
    boolean owner=c.player.getName().getString().equals("LanAlpha");
    if(owner){
     c.player.setYRot(0);c.player.setXRot(0);
     if(tick==15)ClientPlayNetworking.send(new ControlPayload(5,0));
     if(tick==45)ClientPlayNetworking.send(new ControlPayload(5,0));
     if(tick==52||tick==59||tick==113)ClientPlayNetworking.send(new ControlPayload(7,0));
     if(tick==17||tick==65)ClientPlayNetworking.send(new ControlPayload(6,0));
     if(tick==106)ClientPlayNetworking.send(new ControlPayload(5,2));
     if(tick==120)ClientPlayNetworking.send(new ControlPayload(6,2));
     c.options.keyUp.setDown(tick>125&&tick<165);
    }else if(!sawBrushLadder){
     for(var e:c.level.entitiesForRendering())if(e.getCustomName()!=null
       &&e.getCustomName().getString().startsWith(BrushPowers.ART_PREFIX+"LADDER|"))sawBrushLadder=true;
    }
   }
   if(stage==50){
    c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
    if(c.player.getName().getString().equals("LanAlpha")){c.player.setYRot(-40);c.player.setXRot(0);}
    else if(c.level.getEntity(peer) instanceof net.minecraft.client.player.AbstractClientPlayer other){
      var aim=other.position().add(0,1.3,0).subtract(c.player.getEyePosition());
      c.player.setYRot((float)Math.toDegrees(Math.atan2(-aim.x,aim.z)));
      c.player.setXRot((float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance())));
      var renderer=c.getEntityRenderDispatcher().getRenderer(other);
      var avatar=(net.minecraft.client.renderer.entity.state.AvatarRenderState)c.getEntityRenderDispatcher().extractEntity(other,.5f);
      var held=avatar.getMainHandItemStack();
      if(Relics.kind(held).equals("op:heart")&&!avatar.getMainHandItemState().isEmpty()
          &&renderer instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?,?,?> living
          &&living.getModel() instanceof net.minecraft.client.model.player.PlayerModel model){
        model.setupAnim(avatar);
        var arm=avatar.mainArm==net.minecraft.world.entity.HumanoidArm.LEFT?model.leftArm:model.rightArm;
        if(arm.xRot < -1)wildPeer=1;
      }
      if(tick==36&&wildPeer==1)net.minecraft.client.Screenshot.grab(c.gameDirectory,"op-op-heart-observer.png",c.gameRenderer.mainRenderTarget(),1,message->{});
    }
   }
   if (stage == 51) {
    c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
    c.player.setYRot(0);
    c.player.setXRot(tick < 48 ? 25 : 0);
    if (tick == 40 || tick == 85) {
      net.minecraft.client.Screenshot.grab(c.gameDirectory, tick == 40 ? "terraced-field.png" : "air-vortex-funnel.png",
          c.gameRenderer.mainRenderTarget(), 1, message -> {});
    }
    if (tick >= 55) {
      // The render cache is populated only when a tracked anchor submits its terrain mesh.
      var cache = TerrainFieldRenderer.class.getDeclaredField("meshes");
      cache.setAccessible(true);
      var kinds = new java.util.HashSet<Integer>();
      for (var key : ((java.util.Map<?, ?>)cache.get(null)).keySet()) {
        var kind = key.getClass().getDeclaredMethod("kind");
        kind.setAccessible(true);
        var anchor = key.getClass().getDeclaredMethod("anchor");
        anchor.setAccessible(true);
        var location = (net.minecraft.world.phys.Vec3)anchor.invoke(key);
        if (location.z >= 48 && location.subtract(c.player.position()).horizontalDistanceSqr() > 26 * 26) {
          kinds.add((Integer)kind.invoke(key));
        }
      }
      if (kinds.contains(5) && kinds.contains(10)) wildPeer = 3;
    }
   }
   if(tick%5==0&&ClientPlayNetworking.canSend(MultiplayerProbe.TYPE)){int timeOwn=0,timeOther=0;for(var entity:c.level.entitiesForRendering())if(entity instanceof net.minecraft.world.entity.Display.BlockDisplay d&&d.getCustomName()!=null&&d.getCustomName().getString().startsWith("cb_time_1|")){var data=TimeRenderer.extract(d);if(data!=null&&data.skin()!=null){if(d.getCustomName().getString().endsWith("|"+c.player.getUUID()))timeOwn++;else timeOther++;}}int displays=0;for(var e:c.level.entitiesForRendering())if(e.getCustomName()!=null&&e.getCustomName().getString().startsWith("cb_"))displays++;if(!c.level.hasChunkAt(c.player.blockPosition()))displays=-1;ClientPlayNetworking.send(new MultiplayerProbe(1,stage,c.level.getEntity(peer)==null?-1:peer,tick,CelestialVisuals.flags(c.player.getId()),CelestialVisuals.flags(peer),AzureVisuals.flags(c.player.getId()),AzureVisuals.flags(peer),NatureVisuals.flags(c.player.getId()),NatureVisuals.flags(peer),stage>=16?timeOwn:stage>=12?LuffyVisuals.flags(c.player.getId()):ZoanVisuals.flags(c.player.getId()),stage==MultiplayerProbe.SHACKLES_STAGE?(sawWaterWhip?1:0):stage==MultiplayerProbe.BRUSH_STAGE?(sawBrushLadder?1:0):stage>=43&&stage<=51?wildPeer:stage>=16?timeOther:stage>=12?LuffyVisuals.flags(peer):ZoanVisuals.flags(peer),displays,c.player.getX(),c.player.getY(),c.player.getZ()));}
   if(stage==9&&tick>20){System.out.println("CREEPERBORN_NATIVE_MULTIPLAYER_CLIENT_PASSED "+c.player.getName().getString());c.stop();}
  }catch(Throwable error){error.printStackTrace();System.exit(1);}});
 }
}
