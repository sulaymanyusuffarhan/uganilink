import {openDatabase} from './db.js';
import bcrypt from 'bcryptjs';
const {ADMIN_EMAIL,ADMIN_PASSWORD,ADMIN_NAME='Administrator'}=process.env;
if(!ADMIN_EMAIL||!/^\S+@\S+\.\S+$/.test(ADMIN_EMAIL)||!ADMIN_PASSWORD||ADMIN_PASSWORD.length<12||Buffer.byteLength(ADMIN_PASSWORD)>72){console.error('Set ADMIN_EMAIL and ADMIN_PASSWORD (12–72 characters) in the environment.');process.exit(1)}
const db=await openDatabase();
try{await db.run('INSERT INTO users(name,email,password,role) VALUES(?,?,?,?)',ADMIN_NAME,ADMIN_EMAIL.toLowerCase(),await bcrypt.hash(ADMIN_PASSWORD,12),'superadmin');console.log('Administrator created. Remove the setup credentials from your environment.')}catch(e){console.error('Could not create administrator; ensure the email is unique.');process.exitCode=1}finally{await db.close()}
