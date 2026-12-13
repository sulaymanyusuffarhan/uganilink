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
    let returnsId=postgres && /^\s*INSERT\s+INTO\s+(?:users|media|courses|course_sections|course_lessons|quiz_questions)\b/i.test(sql);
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
    `CREATE TABLE IF NOT EXISTS media(id ${id},filename TEXT UNIQUE NOT NULL,original_name TEXT NOT NULL,mime TEXT NOT NULL,size INTEGER NOT NULL,created_by INTEGER NOT NULL REFERENCES users(id),created_at ${timestamp} DEFAULT CURRENT_TIMESTAMP)`,
    `CREATE TABLE IF NOT EXISTS courses(id ${id},owner_id INTEGER NOT NULL REFERENCES users(id),title TEXT NOT NULL,subtitle TEXT NOT NULL DEFAULT '',description TEXT NOT NULL DEFAULT '',objectives TEXT NOT NULL DEFAULT '',prerequisites TEXT NOT NULL DEFAULT '',audience TEXT NOT NULL DEFAULT '',category TEXT NOT NULL DEFAULT '',language TEXT NOT NULL DEFAULT 'English',level TEXT NOT NULL DEFAULT 'Beginner',status TEXT NOT NULL DEFAULT 'draft',created_at ${timestamp} DEFAULT CURRENT_TIMESTAMP)`,
    `CREATE TABLE IF NOT EXISTS course_sections(id ${id},course_id INTEGER NOT NULL REFERENCES courses(id) ON DELETE CASCADE,title TEXT NOT NULL,position INTEGER NOT NULL DEFAULT 0)`,
    `CREATE TABLE IF NOT EXISTS course_lessons(id ${id},section_id INTEGER NOT NULL REFERENCES course_sections(id) ON DELETE CASCADE,title TEXT NOT NULL,body TEXT NOT NULL DEFAULT '',media_id INTEGER REFERENCES media(id),resource_id INTEGER REFERENCES media(id),position INTEGER NOT NULL DEFAULT 0)`,
    `CREATE TABLE IF NOT EXISTS course_enrollments(id ${id},course_id INTEGER NOT NULL REFERENCES courses(id),user_id INTEGER NOT NULL REFERENCES users(id),created_at ${timestamp} DEFAULT CURRENT_TIMESTAMP,UNIQUE(course_id,user_id))`,
    `CREATE TABLE IF NOT EXISTS payment_orders(ref TEXT PRIMARY KEY,user_id INTEGER NOT NULL REFERENCES users(id),course_id INTEGER NOT NULL REFERENCES courses(id),kind TEXT NOT NULL,amount INTEGER NOT NULL,currency TEXT NOT NULL DEFAULT 'TZS',token TEXT UNIQUE,status TEXT NOT NULL DEFAULT 'pending',created_at_ms ${bigint} NOT NULL,paid_at_ms ${bigint},expires_at_ms ${bigint})`,
    `CREATE UNIQUE INDEX IF NOT EXISTS payment_orders_one_pending ON payment_orders(user_id,course_id) WHERE status='pending'`,
    `CREATE INDEX IF NOT EXISTS payment_orders_user_course ON payment_orders(user_id,course_id,status)`,
    `CREATE TABLE IF NOT EXISTS lesson_progress(user_id INTEGER NOT NULL REFERENCES users(id),lesson_id INTEGER NOT NULL REFERENCES course_lessons(id),completed_at ${timestamp} DEFAULT CURRENT_TIMESTAMP,PRIMARY KEY(user_id,lesson_id))`,
    `CREATE TABLE IF NOT EXISTS lesson_captions(lesson_id INTEGER NOT NULL REFERENCES course_lessons(id) ON DELETE CASCADE,language TEXT NOT NULL,body TEXT NOT NULL,PRIMARY KEY(lesson_id,language))`,
    `CREATE TABLE IF NOT EXISTS quiz_questions(id ${id},lesson_id INTEGER NOT NULL REFERENCES course_lessons(id) ON DELETE CASCADE,question TEXT NOT NULL,options_json TEXT NOT NULL,correct_index INTEGER NOT NULL,position INTEGER NOT NULL DEFAULT 0)`,
    `CREATE TABLE IF NOT EXISTS quiz_attempts(id ${id},lesson_id INTEGER NOT NULL REFERENCES course_lessons(id),user_id INTEGER NOT NULL REFERENCES users(id),correct INTEGER NOT NULL,total INTEGER NOT NULL,created_at ${timestamp} DEFAULT CURRENT_TIMESTAMP)`
  ];
  for(const sql of statements) await query(sql);
  // Additive migrations also work for existing local installations.
  for(const [table,column,definition] of [['course_sections','translation_source',"TEXT DEFAULT 'manual'"],['quiz_questions','question_sw',"TEXT DEFAULT ''"],['quiz_questions','options_sw_json',"TEXT DEFAULT '[]'"],['quiz_questions','translation_source',"TEXT DEFAULT 'manual'"],['courses','one_time_price','INTEGER NOT NULL DEFAULT 0'],['courses','subscription_price','INTEGER NOT NULL DEFAULT 0'],['content','translation_source',"TEXT DEFAULT 'manual'"],['courses','translation_source',"TEXT DEFAULT 'manual'"],['course_lessons','translation_source',"TEXT DEFAULT 'manual'"],['content','title_sw',"TEXT DEFAULT ''"],['content','description_sw',"TEXT DEFAULT ''"],['courses','title_sw',"TEXT DEFAULT ''"],['courses','subtitle_sw',"TEXT DEFAULT ''"],['courses','description_sw',"TEXT DEFAULT ''"],['courses','objectives_sw',"TEXT DEFAULT ''"],['courses','prerequisites_sw',"TEXT DEFAULT ''"],['courses','audience_sw',"TEXT DEFAULT ''"],['course_sections','title_sw',"TEXT DEFAULT ''"],['course_lessons','title_sw',"TEXT DEFAULT ''"],['course_lessons','body_sw',"TEXT DEFAULT ''"],['courses','demo','INTEGER DEFAULT 0'],['content','attachment','TEXT DEFAULT \'\''],['experts','experience','TEXT DEFAULT \'\''],['experts','availability','TEXT DEFAULT \'\'']]) {
    if(postgres) await query(`ALTER TABLE ${table} ADD COLUMN IF NOT EXISTS ${column} ${definition}`);
    else if(!(await all(`PRAGMA table_info(${table})`)).some(x=>x.name===column)) await query(`ALTER TABLE ${table} ADD COLUMN ${column} ${definition}`);
  }
  return {postgres,query,all,one,run,close:async()=>postgres?pool.end():sqlite.close()};
}
