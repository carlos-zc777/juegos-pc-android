package com.winlator.cmod.sencillo;
import java.io.*; import java.nio.file.*;
public class PruebaMotor {
  static int mal=0; static void ok(String q, Object a, Object b){ boolean v=a.equals(b); if(!v)mal++; System.out.println((v?"bien  ":"MAL   ")+q+": "+a+(v?"":" esperaba "+b)); }
  static File hacer(Path r,String... fs)throws Exception{ for(String f:fs){Path p=r.resolve(f); if(f.endsWith("/")) Files.createDirectories(p); else {Files.createDirectories(p.getParent()); Files.write(p,new byte[64]);}} return r.resolve(fs[0]).toFile(); }
  static void t(String q, Motor.Tipo e, String... fs)throws Exception{ ok(q, Motor.de(hacer(Files.createTempDirectory("m"),fs)).tipo, e);}
  public static void main(String[] a)throws Exception{
    t("unity",Motor.Tipo.UNITY,"Muck.exe","Muck_Data/"); t("unity dll",Motor.Tipo.UNITY,"J.exe","UnityPlayer.dll");
    t("unreal",Motor.Tipo.UNREAL,"Hk/Binaries/Win64/Hk-Win64-Shipping.exe"); t("unreal raiz",Motor.Tipo.UNREAL,"G.exe","Engine/Binaries/","G/Content/Paks/x.pak");
    t("unreal sin shipping",Motor.Tipo.UNREAL,"G/Binaries/Win64/G.exe","G/Content/Paks/x.pak");
    t("renpy",Motor.Tipo.RENPY,"D.exe","renpy/","game/"); t("gamemaker",Motor.Tipo.GAMEMAKER,"U.exe","data.win");
    t("rpg mv",Motor.Tipo.RPGMAKER,"Game.exe","www/js/rpg_core.js"); t("rpg vx",Motor.Tipo.RPGMAKER,"Game.exe","System/RGSS301.dll"); t("rpg 2000",Motor.Tipo.RPGMAKER,"RPG_RT.exe","RPG_RT.ldb");
    t("source",Motor.Tipo.SOURCE,"left4dead2.exe","bin/launcher.dll"); t("otro",Motor.Tipo.OTRO,"x.exe");
    for(int v:new int[]{3,4}){ Path d=Files.createTempDirectory("g"); Files.write(d.resolve("J.exe"),new byte[9]); byte[] b=new byte[20]; b[0]='G';b[1]='D';b[2]='P';b[3]='C';b[4]=1;b[8]=(byte)v; Files.write(d.resolve("J.pck"),b); ok("godot"+v,Motor.de(d.resolve("J.exe").toFile()).tipo,v==3?Motor.Tipo.GODOT3:Motor.Tipo.GODOT4);}
    ok("exe de ceros: bits",Motor.de(hacer(Files.createTempDirectory("m"),"z.exe")).bits,0);
    ok("exe que no existe: bits",Motor.de(new File("/no/x.exe")).bits,0);
    ok("version",Plan.conVersion("version=1.10.3-arm64ec-async,framerate=0,async=1","async-1.10.3"),"version=async-1.10.3,framerate=0,async=1");
    ok("version en medio",Plan.conVersion("a=1,version=2,vkd3dVersion=none","9"),"version=9,a=1,vkd3dVersion=none"); ok("version vacia",Plan.conVersion("","9"),"version=9");
    ok("nombre cortado",Procesos.esDeWine("3DPlatformer.ex","E:\\Juegos PC\\3DPlatformer.exe\0",""),true);
    ok("nombre cortado entero",Procesos.nombre("3DPlatformer.ex","E:\\Juegos PC\\3DPlatformer.exe\0-x\0"),"3DPlatformer.exe");
    ok("nombre cambiado por el juego",Procesos.nombre("UnityMain","C:/a b/Mi Juego Largo.exe\0"),"Mi Juego Largo.exe");
    ok("solo por el binario",Procesos.esDeWine("Main","","/data/x/opt/proton/bin/wine-preloader"),true);
    ok("nombre corto",Procesos.nombre("Dolphin-32.exe","otra cosa"),"Dolphin-32.exe");
    ok("winemenubuilder",Procesos.nombre("winemenubuilder","C:\\windows\\system32\\winemenubuilder.exe\0"),"winemenubuilder.exe");
    ok("wineserver",Procesos.nombre("wineserver","/data/x/bin/wineserver\0"),"wineserver");
    ok("no es de Wine",Procesos.esDeWine("libpulseaudio.s","/data/x/pulseaudio/libpulseaudio.so\0","/data/x/pulseaudio/libpulseaudio.so")||Procesos.esDeWine("sh","sh\0-c\0abrir juego.exe\0","/system/bin/sh"),false);
    ok("título de carpeta Windows",BuscadorDeJuego.titulo(new File("/d/Windows"),new File("/d/Windows/3DPlatformer.exe")),"3DPlatformer");
    ok("título normal",BuscadorDeJuego.titulo(new File("/d/Hollow.Knight_v1.5"),new File("/d/x/hk.exe")),"Hollow Knight");
    Path pr=Files.createTempDirectory("proc"); Files.createDirectories(pr.resolve("task/7")); Files.createDirectories(pr.resolve("task/8"));
    String st=" S 1 1 1 0 -1 0 0 0 0 0 %d %d 0 0 20 0 1 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 17 %d 0 0 0 0 0";
    Hilos h=new Hilos(100); Files.writeString(pr.resolve("task/7/stat"),"7 (Unity) Main)"+String.format(st,100,0,6)); Files.writeString(pr.resolve("task/8/stat"),"8 (b)"+String.format(st,5,5,1));
    ok("hilos primera vez",h.medir(pr.toFile(),1_000_000_000L).size(),0);
    Files.writeString(pr.resolve("task/7/stat"),"7 (Unity) Main)"+String.format(st,500,50,7)); Files.writeString(pr.resolve("task/8/stat"),"8 (b)"+String.format(st,30,30,1));
    java.util.List<Hilos.Hilo> hh=h.medir(pr.toFile(),6_000_000_000L); ok("hilo que más trabaja",hh.get(0).nombre+" "+hh.get(0).uso+" "+hh.get(0).nucleo,"Unity) Main 90 7"); ok("suma de hilos",Hilos.suma(hh),100);
    ok("máscara",Reparto.mascara("4,5,6,7")+" "+Reparto.mascara("0,1,2,3,4,5,6,7"),"f0 ff");
    for(int caso=0;caso<4;caso++){ Reparto r=new Reparto(); java.util.Random az=new java.util.Random(7); double[][] nivel={{36,44,40},{36,37,36},{44,36,50},{36,30,31}};
      if(caso==0) for(int i=0;i<4;i++) r.anotar(i==3?0:30);
      int base=r.rondas(); while(r.rondas()<base+6) r.anotar(nivel[caso][r.toca().ordinal()]*(0.92+0.16*az.nextDouble()));
      if(caso>0) ok("reparto caso "+caso,r.ganadora(),caso==2?Reparto.Forma.PESADOS:Reparto.Forma.NORMAL); else ok("reparto caso 0",r.ganadora(),Reparto.Forma.RAPIDOS); }
    Reparto corto=new Reparto(); for(int i=0;i<6;i++) corto.anotar(corto.toca()==Reparto.Forma.NORMAL?20:60); ok("con pocas rondas no decide",corto.ganadora(),Reparto.Forma.NORMAL);
    java.util.List<Double> med=new java.util.ArrayList<>(java.util.List.of(0.0,0.0,60.0,62.0,60.0)); for(int i=0;i<9;i++) med.add(60.0); for(int i=0;i<13;i++) med.add(30.0+i); ok("mediana con pocas medidas",Opciones.mediana(med),0.0); med.add(43.0); ok("mediana sin menús",Opciones.mediana(med),36.5);
    ok("mejor opción",Opciones.mejor(Opciones.leer("34.0;52.5;36.0;55.1;")),3); ok("diferencia de casualidad",Opciones.mejor(Opciones.leer("34.0;36.5;0.0;37.0;")),0); ok("leer vacío",Opciones.leer("").size(),0);
    ok("tanda guardada",Opciones.Tanda.de("U34.0;").name()+Opciones.Tanda.de("P").name(),"UNITYPIEZAS"); ok("tanda vacía",Opciones.leer("P".substring(1)).size(),0);
    ok("DXVK nuevo",Plan.conVersion("version=1.10.3-arm64ec-async,framerate=0,async=1",Opciones.DXVK_NUEVO),"version=2.6.2-arm64ec-gplasync,framerate=0,async=1");
    ok("mejor DXVK",Opciones.mejor(Opciones.leer("34.0;45.0;")),1); ok("DXVK que no abre",Opciones.mejor(Opciones.leer("34.0;0.0;")),0);
    for(String f:a){Motor m=Motor.de(new File(f)); System.out.println(new File(f).getName()+" -> "+m.tipo+" "+m.bits+" "+m.dlls); int i=0; for(var p:Plan.para(m,"version=1.10.3-arm64ec-async,framerate=0")) System.out.println("   "+(i++)+" "+p);}
    System.out.println(mal==0?"TODO BIEN":"FALLAN "+mal);
  }}
