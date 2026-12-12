import js from '@eslint/js'
import vue from 'eslint-plugin-vue'
import tseslint from 'typescript-eslint'

export default tseslint.config(
  { ignores: ['dist', 'node_modules'] },
  js.configs.recommended,
  ...tseslint.configs.recommended,
  ...vue.configs['flat/essential'],
  // The standalone homepage loads these files as classic scripts.
  {
    files: ['public/homepage/*.js'],
    languageOptions: {
      sourceType: 'script',
      globals: {
        Blob: 'readonly',
        FileReader: 'readonly',
        FormData: 'readonly',
        URL: 'readonly',
        atob: 'readonly',
        clearTimeout: 'readonly',
        confirm: 'readonly',
        crypto: 'readonly',
        document: 'readonly',
        fetch: 'readonly',
        indexedDB: 'readonly',
        localStorage: 'readonly',
        location: 'readonly',
        setTimeout: 'readonly',
        structuredClone: 'readonly',
        window: 'readonly',
      },
    },
  },
  {
    files: ['public/homepage/app.js'],
    languageOptions: {
      globals: {
        attachmentDownloads: 'readonly',
        cloud: 'readonly',
        editorAssetSnapshot: 'readonly',
        editorAssets: 'readonly',
        editorSaving: 'readonly',
        imageAsset: 'readonly',
        prepareReaderAssets: 'readonly',
        resetEditorAssets: 'readonly',
        resetEditorPreview: 'readonly',
        resolveAsset: 'readonly',
        saveCloudState: 'readonly',
        setEditorSaving: 'readonly',
        storeEditorAssets: 'readonly',
        syncCategory: 'readonly',
        useReaderAssets: 'readonly',
      },
    },
  },
  {
    files: ['public/homepage/categories.js'],
    languageOptions: {
      globals: {
        $: 'readonly',
        activeFilter: 'writable',
        closeCategory: 'readonly',
        cloud: 'readonly',
        data: 'writable',
        editorBaseline: 'writable',
        editorBuffers: 'readonly',
        esc: 'readonly',
        notify: 'readonly',
        persist: 'readonly',
        renderPosts: 'readonly',
        syncCategory: 'readonly',
        updateEditorState: 'readonly',
      },
    },
  },
  {
    files: ['public/homepage/cloud.js'],
    languageOptions: {
      globals: {
        $: 'readonly',
        activeFilter: 'writable',
        activeTag: 'writable',
        data: 'writable',
        editPostId: 'readonly',
        editorAssets: 'readonly',
        editorBaseline: 'readonly',
        editorBuffers: 'readonly',
        editorSaving: 'readonly',
        editorSnapshot: 'readonly',
        exportSnapshot: 'readonly',
        notify: 'readonly',
        pendingAssets: 'readonly',
        query: 'writable',
        readLegacyAsset: 'readonly',
        renderPosts: 'readonly',
        renderProjects: 'readonly',
        safeUrl: 'readonly',
        storageKey: 'readonly',
        syncCategory: 'readonly',
        today: 'readonly',
        validData: 'readonly',
      },
    },
  },
  {
    files: ['public/homepage/projects.js'],
    languageOptions: {
      globals: {
        $: 'readonly',
        cloud: 'readonly',
        data: 'readonly',
        esc: 'readonly',
        notify: 'readonly',
        persist: 'readonly',
        safeUrl: 'readonly',
        toastTimer: 'writable',
      },
    },
  },
  {
    files: ['public/homepage/writing.js'],
    languageOptions: {
      globals: {
        $: 'readonly',
        data: 'readonly',
        downloadCloudAsset: 'readonly',
        esc: 'readonly',
        markdown: 'readonly',
        notify: 'readonly',
        today: 'readonly',
        updateEditorState: 'readonly',
        uploadCloudAsset: 'readonly',
      },
    },
  },
  {
    files: ['**/*.ts', '**/*.vue'],
    languageOptions: { parserOptions: { parser: tseslint.parser } },
    rules: {
      'no-undef': 'off',
      '@typescript-eslint/no-explicit-any': 'off',
      'vue/multi-word-component-names': 'off'
    }
  }
)
