#!/usr/bin/env python3
"""Generate typed LCF field metadata from the pinned liblcf MIT source tarball."""
import csv, sys, tarfile, json
with tarfile.open(sys.argv[1]) as t:
 def rows(name):
  path=next(n for n in t.getnames() if n.endswith('/generator/csv/'+name+'.csv'))
  return list(csv.DictReader(t.extractfile(path).read().decode().splitlines()))
 structs={r['Structure']:r for r in rows('structs')+rows('structs_easyrpg') if r['Type'] in ('ldb','lmu','lmt')}
 field={}
 for r in rows('fields')+rows('fields_easyrpg'):
  if r['Structure'] in structs and r['Index']:
   k=(r['Structure'],int(r['Index'],16));v=(r['Field'],r['Type'],r['Size Field?'])
   if k in field and field[k]!=v: raise ValueError((k,field[k],v))
   field[k]=v
print('''package yuri.vnsvault.vn;
// Generated from EasyRPG/liblcf 2df84eb9dc9ce239dc0627763f7e4c92e9a2aabb CSV schemas.
// Copyright (c) liblcf authors. MIT license: see third_party/yuri-easy-native/LIBLCF-LICENSE.txt.
// Regenerate with tools/generate-easy-lcf-schema.py from the pinned source tarball.
import java.util.*;
final class EasyLcfSchema {
 static final class Field {
  final String name,type;final boolean size;
  Field(String name,String type,boolean size){this.name=name;this.type=type;this.size=size;}
 }
 static final Map<String,Map<Integer,Field>> FIELDS=new HashMap<>();
 static final Set<String> INDEXED=new HashSet<>(),STRUCTS=new HashSet<>();
 static void add(String structure,int id,String name,String type,boolean size){FIELDS.computeIfAbsent(structure,k->new HashMap<>()).put(id,new Field(name,type,size));}
 static Field get(String structure,int id){Map<Integer,Field> fields=FIELDS.get(structure);return fields==null?null:fields.get(id);}
 static {''')
print('  Collections.addAll(STRUCTS,'+','.join(json.dumps(k) for k,v in structs.items() if v['Index available?'] in ('0','1'))+');')
print('  Collections.addAll(INDEXED,'+','.join(json.dumps(k) for k,v in structs.items() if v['Index available?']=='1')+');')
for (s,id),(name,typ,size) in sorted(field.items()):
 print('  add(%s,0x%X,%s,%s,%s);'%(json.dumps(s),id,json.dumps(name),json.dumps(typ),'true' if size=='t' else 'false'))
print(' }\n}')
