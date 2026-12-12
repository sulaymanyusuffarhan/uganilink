import {DatabaseSync} from 'node:sqlite';
import bcrypt from 'bcryptjs';
const {ADMIN_EMAIL,ADMIN_PASSWORD,ADMIN_NAME='Administrator',DB_PATH='./data/uganilink.db'}=process.env;
if(!ADMIN_EMAIL||!/^\S+@\S+\.\S+$/.test(ADMIN_EMAIL)||!ADMIN_PASSWORD||ADMIN_PASSWORD.length<12||ADMIN_PASSWORD.length>72){console.error('Set ADMIN_EMAIL and ADMIN_PASSWORD (12–72 characters) in the environment.');process.exit(1)}
try{const db=new DatabaseSync(DB_PATH);db.prepare('INSERT INTO users(name,email,password,role) VALUES(?,?,?,?)').run(ADMIN_NAME,ADMIN_EMAIL.toLowerCase(),bcrypt.hashSync(ADMIN_PASSWORD,12),'superadmin');console.log('Administrator created. Remove the setup credentials from your environment.');db.close()}catch(e){console.error('Could not create administrator. Start the application once to initialize the database and ensure the email is unique.');process.exit(1)}
