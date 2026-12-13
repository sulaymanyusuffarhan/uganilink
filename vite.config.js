import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import uiTextPlugin from './scripts/ui-text-plugin.js';
export default defineConfig({plugins:[react({babel:{plugins:[uiTextPlugin]}})],server:{host:'0.0.0.0',allowedHosts:true,proxy:{'/api':'http://127.0.0.1:3001'}}});
