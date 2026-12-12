import { DatabaseSync } from 'node:sqlite';
import { Pool } from 'pg';
import fs from 'node:fs';
import path from 'node:path';

// PostgreSQL is selected by DATABASE_URL; SQLite remains available for local demos.
export async function openDatabase() {
  const postgres = Boolean(process.env.DATABASE_URL);
  let pool, sqlite;
  if (postgres) pool = new Pool({connectionString: process.env.DATABASE_URL, max: Number(process.env.DB_POOL_SIZE || 10)});
  else {
    const filename=process.env.DB_PATH || './data/uganilink.db';
    fs.mkdirSync(path.dirname(filename),{recursive:true});
    sqlite=new DatabaseSync(filename); sqlite.exec('PRAGMA foreign_keys=ON; PRAGMA journal_mode=WAL;');
  }
  const translate = sql => { let i=0; return sql.replace(/\?/g,()=>`$${++i}`); };
  async function query(sql,args=[]){
    if(postgres) return pool.query(translate(sql),args);
    const statement=sqlite.prepare(sql);
    if(/^\s*(SELECT|PRAGMA|WITH)\b/i.test(sql)) return {rows:statement.all(...args)};
    const r=statement.run(...args);return {rows:[],rowCount:Number(r.changes),lastInsertRowid:Number(r.lastInsertRowid)};
  }
  const all=async(sql,...args)=>(await query(sql,args)).rows;
  const one=async(sql,...args)=>(await all(sql,...args))[0];
  const run=async(sql,...args)=>{
    let returnsId=postgres && /^\s*INSERT\s+INTO\s+(?:users|media)\b/i.test(sql);
    let r=await query(returnsId?sql+' RETURNING id':sql,args);
    return {changes:r.rowCount,lastInsertRowid:returnsId?r.rows[0].id:r.lastInsertRowid};
  };
  const id=postgres?'SERIAL PRIMARY KEY':'INTEGER PRIMARY KEY';
  const timestamp=postgres?'TIMESTAMP':'TEXT';
  const bigint=postgres?'BIGINT':'INTEGER';
  const statements=[
    `CREATE TABLE IF NOT EXISTS users(id ${id}, name TEXT NOT NULL, email TEXT UNIQUE NOT NULL, password TEXT NOT NULL, role TEXT NOT NULL DEFAULT 'farmer', region TEXT DEFAULT '', created_at ${timestamp} DEFAULT CURRENT_TIMESTAMP)`,
    `CREATE TABLE IF NOT EXISTS sessions(token_hash TEXT PRIMARY KEY,user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,expires_at ${bigint} NOT NULL)`,
    `CREATE TABLE IF NOT EXISTS content(id ${id}, type TEXT NOT NULL,title TEXT NOT NULL,description TEXT NOT NULL,category TEXT DEFAULT '',crop TEXT DEFAULT '',language TEXT DEFAULT 'English',format TEXT DEFAULT 'Article',image TEXT DEFAULT '',status TEXT DEFAULT 'published',demo INTEGER DEFAULT 0,created_at ${timestamp} DEFAULT CURRENT_TIMESTAMP)`,
    `CREATE TABLE IF NOT EXISTS experts(id ${id},user_id INTEGER REFERENCES users(id),name TEXT NOT NULL,specialty TEXT NOT NULL,region TEXT NOT NULL,qualification TEXT DEFAULT '',languages TEXT DEFAULT 'English, Kiswahili',verified INTEGER DEFAULT 0,demo INTEGER DEFAULT 0)`,
    `CREATE TABLE IF NOT EXISTS registrations(id ${id},user_id INTEGER NOT NULL REFERENCES users(id),content_id INTEGER NOT NULL REFERENCES content(id),created_at ${timestamp} DEFAULT CURRENT_TIMESTAMP,UNIQUE(user_id,content_id))`,
    `CREATE TABLE IF NOT EXISTS questions(id ${id},user_id INTEGER NOT NULL REFERENCES users(id),expert_id INTEGER REFERENCES experts(id),subject TEXT NOT NULL,body TEXT NOT NULL,response TEXT DEFAULT '',created_at ${timestamp} DEFAULT CURRENT_TIMESTAMP)`,
    `CREATE TABLE IF NOT EXISTS audit(id ${id},actor_id INTEGER,action TEXT NOT NULL,created_at ${timestamp} DEFAULT CURRENT_TIMESTAMP)`,
    `CREATE TABLE IF NOT EXISTS password_resets(token_hash TEXT PRIMARY KEY,user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,expires_at ${bigint} NOT NULL)`,
    `CREATE TABLE IF NOT EXISTS site_content(key TEXT NOT NULL, language TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY(key,language))`,
    `CREATE TABLE IF NOT EXISTS media(id ${id},filename TEXT UNIQUE NOT NULL,original_name TEXT NOT NULL,mime TEXT NOT NULL,size INTEGER NOT NULL,created_by INTEGER NOT NULL REFERENCES users(id),created_at ${timestamp} DEFAULT CURRENT_TIMESTAMP)`
  ];
  for(const sql of statements) await query(sql);
  // Additive migrations also work for existing local installations.
  for(const [table,column,definition] of [['content','attachment','TEXT DEFAULT \'\''],['experts','experience','TEXT DEFAULT \'\''],['experts','availability','TEXT DEFAULT \'\'']]) {
    if(postgres) await query(`ALTER TABLE ${table} ADD COLUMN IF NOT EXISTS ${column} ${definition}`);
    else if(!(await all(`PRAGMA table_info(${table})`)).some(x=>x.name===column)) await query(`ALTER TABLE ${table} ADD COLUMN ${column} ${definition}`);
  }
  return {postgres,query,all,one,run,close:async()=>postgres?pool.end():sqlite.close()};
}
