module.exports = {
    extends: [require.resolve('@umijs/max/eslint')],
    noInlineConfig: true,
    rules: {
        eqeqeq: 'off',
        '@typescript-eslint/no-use-before-define': 'off',
        '@typescript-eslint/no-unused-vars': [
            'warn',
            {
                argsIgnorePattern: '^_',
                caughtErrorsIgnorePattern: '^_',
                ignoreRestSiblings: true,
                varsIgnorePattern: '^_'
            }
        ],
        'no-promise-executor-return': 'off',
        'react/no-unknown-property': 'off',
        'react/button-has-type': 'off',
        'no-param-reassign': 'off',
        '@typescript-eslint/no-loop-func': 'off',
        '@typescript-eslint/ban-types': 'off',
        '@typescript-eslint/no-unused-expressions': 'off',
        '@typescript-eslint/no-redeclare': 'off',
        'no-useless-escape': 'off'
    }
}
