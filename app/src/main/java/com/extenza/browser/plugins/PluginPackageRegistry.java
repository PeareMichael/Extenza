package com.extenza.browser.plugins;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.charset.*;
import java.security.*;
import java.util.*;
import java.util.regex.Pattern;

/** Persistent fail-closed registry reconstructed from host-owned install records. */
public final class PluginPackageRegistry {
 private static final Object LOCK=new Object();
 private static final Pattern ID=Pattern.compile("^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9-]*)+$");
 private static final Pattern VER=Pattern.compile("^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$");
 private static final Pattern HASH=Pattern.compile("^[0-9a-f]{64}$");
 private final Path root;
 public PluginPackageRegistry(File privateRoot)throws IOException{
  if(privateRoot==null||Files.isSymbolicLink(privateRoot.toPath()))throw new IOException("Unsafe plugin root");
  if(!privateRoot.exists()&&!privateRoot.mkdirs())throw new IOException("Cannot create plugin root");
  if(!privateRoot.isDirectory())throw new IOException("Plugin root is not a directory");
  root=privateRoot.getCanonicalFile().toPath();
 }
 public ScanResult scan()throws IOException{
  synchronized(LOCK){List<InstalledPackage> ok=new ArrayList<>();List<String> issues=new ArrayList<>();
   File[] dirs=root.toFile().listFiles();if(dirs==null)throw new IOException("Cannot enumerate plugin root");
   for(File dir:dirs){String id=dir.getName();if(id.startsWith(".incoming-")||id.startsWith(".staging-")||id.startsWith(".removing-"))continue;
    if(!ID.matcher(id).matches()){issues.add("Unexpected registry entry: "+id);continue;}
    try{ok.add(read(dir.toPath(),id));}catch(IOException e){issues.add(id+": "+(e.getMessage()==null?"invalid package":e.getMessage()));}
   }return new ScanResult(ok,issues);
  }
 }
 public void uninstall(String id)throws IOException{
  if(id==null||!ID.matcher(id).matches())throw new IOException("Invalid plugin ID");
  synchronized(LOCK){Path source=root.resolve(id);InstalledPackage item=read(source,id);
   if(item.enabled||item.verified)throw new IOException("Unexpected trust or activation state");
   Path tomb=root.resolve(".removing-"+id+"-"+System.nanoTime());
   try{Files.move(source,tomb,StandardCopyOption.ATOMIC_MOVE);}
   catch(AtomicMoveNotSupportedException e){throw new IOException("Atomic removal unavailable",e);}
   deleteTree(tomb);
  }
 }
 private InstalledPackage read(Path plugin,String id)throws IOException{
  if(Files.isSymbolicLink(plugin)||!Files.isDirectory(plugin))throw new IOException("Unsafe plugin directory");
  File[] versions=plugin.toFile().listFiles();if(versions==null||versions.length!=1)throw new IOException("Expected exactly one installed version");
  Path dir=versions[0].toPath();String version=versions[0].getName();
  if(!VER.matcher(version).matches()||Files.isSymbolicLink(dir)||!Files.isDirectory(dir))throw new IOException("Invalid version directory");
  Path rec=dir.resolve(".extenza-install-record");
  if(Files.isSymbolicLink(rec)||!Files.isRegularFile(rec)||Files.size(rec)<1||Files.size(rec)>65536)throw new IOException("Invalid install record");
  final String content;try{content=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(Files.readAllBytes(rec))).toString();}
  catch(CharacterCodingException e){throw new IOException("Invalid record encoding");}
  Map<String,String> m=new HashMap<>();for(String line:content.split("\\n",-1)){if(line.isEmpty())continue;int p=line.indexOf('=');if(p<1||m.put(line.substring(0,p),line.substring(p+1))!=null)throw new IOException("Ambiguous install record");}
  if(!"2".equals(m.get("format"))||!id.equals(m.get("id"))||!version.equals(m.get("version"))||!"false".equals(m.get("enabled"))||!"false".equals(m.get("publisherVerified")))throw new IOException("Install record identity/state mismatch");
  String publisher=m.get("publisherId");if(publisher==null||!ID.matcher(publisher).matches())throw new IOException("Invalid publisher ID");
  String name=decode(m.get("name64")),publisherName=decode(m.get("publisherName64")),entry=decode(m.get("entry64"));
  int count=integer(m.get("fileCount"));long expanded=number(m.get("expandedBytes"));
  if(count<1||count>PluginPackageValidator.MAX_ENTRIES||expanded<0||expanded>PluginPackageValidator.MAX_TOTAL_EXPANDED_BYTES)throw new IOException("Inventory bounds invalid");
  Map<String,Entry> expected=new HashMap<>();long sum=0;
  for(int i=0;i<count;i++){String[] a=required(m,"file."+i).split("\\|",-1);if(a.length!=3)throw new IOException("Malformed inventory entry");
   String path=decode(a[0]);long size=number(a[1]);if(!safePath(path)||size<0||size>PluginPackageValidator.MAX_FILE_BYTES||!HASH.matcher(a[2]).matches()||expected.put(path,new Entry(size,a[2]))!=null)throw new IOException("Invalid inventory entry");sum+=size;
  }
  if(m.size()!=11+count||sum!=expanded||!expected.containsKey(entry))throw new IOException("Inventory totals/fields mismatch");
  for(Map.Entry<String,Entry> e:expected.entrySet()){Path f=dir.resolve(e.getKey()).normalize();if(!f.startsWith(dir)||!safeFile(dir,f)||Files.size(f)!=e.getValue().size||!hash(f).equals(e.getValue().hash))throw new IOException("Package payload integrity mismatch");}
  Set<String> actual=new HashSet<>();Files.walkFileTree(dir,new SimpleFileVisitor<Path>(){
   public FileVisitResult preVisitDirectory(Path p,BasicFileAttributes a)throws IOException{if(a.isSymbolicLink())throw new IOException("Symlink in package");return FileVisitResult.CONTINUE;}
   public FileVisitResult visitFile(Path p,BasicFileAttributes a)throws IOException{if(a.isSymbolicLink()||!a.isRegularFile())throw new IOException("Non-regular package file");String rel=dir.relativize(p).toString().replace(File.separatorChar,'/');if(!rel.equals(".extenza-install-record"))actual.add(rel);return FileVisitResult.CONTINUE;}
  });
  if(!actual.equals(expected.keySet()))throw new IOException("Unexpected package files");
  return new InstalledPackage(id,version,name,publisher,publisherName,entry,count,expanded,dir.toFile());
 }
 private boolean safePath(String s){if(s==null||!s.startsWith("plugin/")||s.startsWith("/")||s.contains("\\")||s.contains(":"))return false;String[] p=s.split("/",-1);if(p.length<2||p.length>8)return false;for(String x:p){if(x.isEmpty()||x.equals(".")||x.equals(".."))return false;for(char c:x.toCharArray())if(!(c>='a'&&c<='z')&&!(c>='A'&&c<='Z')&&!(c>='0'&&c<='9')&&c!='.'&&c!='_'&&c!='-')return false;}return true;}
 private boolean safeFile(Path base,Path file)throws IOException{Path p=base;for(Path part:base.relativize(file)){p=p.resolve(part);if(Files.isSymbolicLink(p))return false;}return Files.isRegularFile(file);}
 private String decode(String s)throws IOException{if(s==null)throw new IOException("Missing record field");try{return new String(Base64.getUrlDecoder().decode(s),StandardCharsets.UTF_8);}catch(IllegalArgumentException e){throw new IOException("Bad record encoding");}}
 private String required(Map<String,String> m,String k)throws IOException{String s=m.get(k);if(s==null)throw new IOException("Missing "+k);return s;}
 private long number(String s)throws IOException{try{return Long.parseLong(s);}catch(RuntimeException e){throw new IOException("Invalid record number");}}
 private int integer(String s)throws IOException{long n=number(s);if(n<1||n>Integer.MAX_VALUE)throw new IOException("Invalid record integer");return(int)n;}
 private String hash(Path f)throws IOException{try{MessageDigest d=MessageDigest.getInstance("SHA-256");try(java.io.InputStream in=Files.newInputStream(f)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}StringBuilder s=new StringBuilder();for(byte b:d.digest()){s.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));}return s.toString();}catch(NoSuchAlgorithmException e){throw new IOException("SHA-256 unavailable");}}
 private void deleteTree(Path p)throws IOException{Files.walkFileTree(p,new SimpleFileVisitor<Path>(){public FileVisitResult preVisitDirectory(Path d,BasicFileAttributes a)throws IOException{if(a.isSymbolicLink())throw new IOException("Symlink in removal tree");d.toFile().setWritable(true,true);d.toFile().setExecutable(true,true);return FileVisitResult.CONTINUE;}public FileVisitResult visitFile(Path f,BasicFileAttributes a)throws IOException{f.toFile().setWritable(true,true);Files.delete(f);return FileVisitResult.CONTINUE;}public FileVisitResult postVisitDirectory(Path d,IOException e)throws IOException{if(e!=null)throw e;d.toFile().setWritable(true,true);d.toFile().setExecutable(true,true);Files.delete(d);return FileVisitResult.CONTINUE;}});}
 private static final class Entry{final long size;final String hash;Entry(long s,String h){size=s;hash=h;}}
 public static final class InstalledPackage{
  private final String id,version,name,publisherId,publisherName,entry;private final int count;private final long bytes;private final File dir;private final boolean enabled=false,verified=false;
  InstalledPackage(String i,String v,String n,String p,String pn,String e,int c,long b,File d){id=i;version=v;name=n;publisherId=p;publisherName=pn;entry=e;count=c;bytes=b;dir=d;}
  public String getId(){return id;}public String getVersion(){return version;}public String getName(){return name;}public String getPublisherId(){return publisherId;}public String getPublisherName(){return publisherName;}public String getEntryPath(){return entry;}public int getFileCount(){return count;}public long getExpandedBytes(){return bytes;}public File getDirectory(){return dir;}public boolean isEnabled(){return enabled;}public boolean isPublisherVerified(){return verified;}
 }
 public static final class ScanResult{
  private final List<InstalledPackage> installed;private final List<String> issues;ScanResult(List<InstalledPackage> i,List<String> e){installed=Collections.unmodifiableList(i);issues=Collections.unmodifiableList(e);}
  public List<InstalledPackage> getInstalled(){return installed;}public List<String> getIssues(){return issues;}
 }
}